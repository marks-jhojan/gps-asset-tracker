import sys,time,uuid,sqlite3,hashlib
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
import pytest
from fastapi.testclient import TestClient
from sqlalchemy import create_engine,select,text
from sqlalchemy.orm import sessionmaker
import database,main,models
from migrations import migrate

@pytest.fixture
def client(tmp_path,monkeypatch):
    engine=create_engine('sqlite:///'+str(tmp_path/'test.db'),connect_args={'check_same_thread':False,'timeout':30})
    monkeypatch.setattr(main,'engine',engine)
    monkeypatch.setattr(database,'SessionLocal',sessionmaker(bind=engine,expire_on_commit=False))
    monkeypatch.setattr(main.settings,'ADMIN_TOKEN','audit-admin-'+'x'*40)
    with TestClient(main.app) as c: yield c
    engine.dispose()
def admin(): return {'Authorization':'Bearer '+main.settings.ADMIN_TOKEN}
def credential(c,device='DEVICE_TEST'):
    res=c.post('/api/v1/admin/device-tokens',headers=admin(),json={'device_id':device})
    assert res.status_code==200
    return {'Authorization':'Bearer '+res.json()['token']}
def record(device='DEVICE_TEST',timestamp=None,**changes):
    data=dict(uuid=str(uuid.uuid4()),device_id=device,device_model='EXAMPLE-1',android_version='13',latitude=0.0,longitude=20.0,
        accuracy=5,speed=0,bearing=0,altitude=0,battery_level=80,is_charging=False,network_type='WIFI',provider='gps',timestamp=timestamp or int(time.time()*1000)-1000)
    return dict(data,**changes)
def send(c,auth,records):return c.post('/api/v1/locations/batch',headers=auth,json={'records':records})
def status(device='DEVICE_TEST',**changes):
    return dict(dict(uuid=str(uuid.uuid4()),device_id=device,device_model='EXAMPLE-1',android_version='13',status_event='HEARTBEAT',message='ok',
        timestamp=int(time.time()*1000),battery_level=50,is_charging=False,network_type='WIFI',gps_enabled=True,tracking_enabled=True),**changes)
def test_authentication_and_scope(client):
    assert client.get('/api/v1/devices').status_code==401
    assert client.post('/api/v1/locations/batch',json={'records':[record()]}).status_code==401
    a=credential(client)
    assert client.get('/api/v1/devices',headers=a).status_code==401
    assert send(client,a,[record(device='OTHER')]).status_code==403
    assert send(client,a,[record()]).status_code==200
    assert client.get('/api/v1/devices',headers=admin()).status_code==200
def test_rotation_revokes_prior_credential(client):
    old=credential(client);new=credential(client)
    assert send(client,old,[record()]).status_code==401
    assert send(client,new,[record()]).status_code==200
    client.delete('/api/v1/admin/device-tokens/DEVICE_TEST',headers=admin())
    assert send(client,new,[record()]).status_code==401
@pytest.mark.parametrize('changes',[{'latitude':91},{'longitude':-181},{'accuracy':-1},{'battery_level':101},{'uuid':'wrong'},{'timestamp':-1},{'timestamp':int(time.time()*1000)+600000}])
def test_validation(client,changes):
    a=credential(client);assert send(client,a,[record(**changes)]).status_code==422
def test_batch_bounds(client):
    a=credential(client);assert send(client,a,[]).status_code==422
    assert send(client,a,[record() for _ in range(101)]).status_code==422
def test_batch_idempotency_and_old_positions(client):
    a=credential(client);new=record();old=record(timestamp=new['timestamp']-100000,latitude=5.0)
    assert send(client,a,[new]).status_code==200
    ack=send(client,a,[old,new]).json();assert ack['synced_uuids']==[old['uuid'],new['uuid']]
    d=client.get('/api/v1/devices',headers=admin()).json()[0]
    assert d['last_latitude']==0 and d['last_location_timestamp']==new['timestamp']
    assert abs(d['last_seen']-int(time.time()*1000))<2000
    history=client.get('/api/v1/devices/DEVICE_TEST/history',headers=admin()).json()
    assert len(history['records'])==2
def test_concurrent_retries(client):
    a=credential(client);r=record()
    with ThreadPoolExecutor(max_workers=4) as pool:
        results=list(pool.map(lambda _:send(client,a,[r]).status_code,range(12)))
    assert results==[200]*12
    assert len(client.get('/api/v1/devices/DEVICE_TEST/history',headers=admin()).json()['records'])==1
def test_heartbeat_without_position_and_event_order(client):
    a=credential(client);now=int(time.time()*1000)
    latest=status(timestamp=now,status_event='TRACKING_STOPPED',tracking_enabled=False)
    assert client.post('/api/v1/device/status',headers=a,json=latest).status_code==200
    assert client.post('/api/v1/device/status',headers=a,json=status(timestamp=now-100000)).status_code==200
    d=client.get('/api/v1/devices',headers=admin()).json()[0]
    assert d['is_online'] and not d['tracking_enabled'] and d['last_latitude'] is None
    with database.SessionLocal() as db:
        db.execute(text('UPDATE devices SET last_seen=:t'),{'t':now-181000});db.commit()
    assert not client.get('/api/v1/devices',headers=admin()).json()[0]['is_online']
def test_uuid_collision_is_atomic(client):
    a=credential(client);b=credential(client,'OTHER');r=record(device='OTHER');send(client,b,[r])
    assert send(client,a,[record(),record(uuid=r['uuid'])]).status_code==409
    assert client.get('/api/v1/devices/DEVICE_TEST/history',headers=admin()).json()['records']==[]
def test_history_paginates_beyond_2000_with_stable_snapshot(client):
    a=credential(client);start=int(time.time()*1000)-86400000
    records=[record(timestamp=start+i//2) for i in range(2305)]
    for i in range(0,len(records),100): assert send(client,a,records[i:i+100]).status_code==200
    params={'limit':500};seen=[]
    while True:
        page=client.get('/api/v1/devices/DEVICE_TEST/history',headers=admin(),params=params).json()
        seen.extend(r['uuid'] for r in page['records'])
        if not page['next_cursor']:break
        if len(seen)==500: assert send(client,a,[record(timestamp=start)]).status_code==200
        params={'limit':500,'snapshot_id':page['snapshot_id'],**page['next_cursor']}
    assert len(seen)==len(set(seen))==2305
    assert set(seen)=={r['uuid'] for r in records}
def test_dashboard_and_no_sensitive_cache(client):
    r=client.get('/dashboard/');assert r.status_code==200
    assert "script-src 'self'" in r.headers['content-security-policy']
    assert r.headers['cache-control']=='no-store'
    assert client.get('/dashboard/vendor/leaflet.js').status_code==200
    assert client.get('/api/v1/devices/DEVICE_TEST/history?limit=-1',headers=admin()).status_code==422

def test_event_retry_cannot_rewrite_telemetry(client):
    a=credential(client);event=status(tracking_enabled=False,status_event='TRACKING_STOPPED')
    assert client.post('/api/v1/device/status',headers=a,json=event).status_code==200
    event.update(tracking_enabled=True,status_event='TRACKING_STARTED',timestamp=event['timestamp']+1000)
    assert client.post('/api/v1/device/status',headers=a,json=event).status_code==200
    device=client.get('/api/v1/devices',headers=admin()).json()[0]
    assert device['tracking_enabled'] is False
    assert device['last_status_event']=='TRACKING_STOPPED'

def test_legacy_schema_migration_without_local_data(tmp_path):
    target=tmp_path/'synthetic_legacy.db'
    with sqlite3.connect(target) as db:
        db.executescript((Path(__file__).parent/'legacy_schema.sql').read_text(encoding='utf8'))
        db.execute("INSERT INTO devices (device_id,device_model,android_version,last_seen,last_latitude,last_longitude) VALUES ('LEGACY','EXAMPLE','13',999999,50,50)")
        db.execute("INSERT INTO location_records (id,uuid,device_id,latitude,longitude,accuracy,speed,bearing,altitude,battery_level,is_charging,network_type,provider,timestamp) VALUES (1,'legacy-position','LEGACY',0,20,5,0,0,0,80,0,'NONE','gps',1000)")
        before=db.execute('SELECT * FROM location_records').fetchall()
    engine=create_engine('sqlite:///'+str(target));migrate(engine);migrate(engine)
    with engine.connect() as db:
        assert [tuple(row) for row in db.execute(text('SELECT * FROM location_records'))]==before
        assert tuple(db.execute(text('SELECT last_latitude,last_longitude,last_location_timestamp,last_seen FROM devices')).one())==(0,20,1000,0)
    engine.dispose()

def test_device_profile_round_trip_requires_admin(client):
    auth=credential(client);send(client,auth,[record()])
    url='/api/v1/admin/device-profiles/DEVICE_TEST'
    payload=dict(display_name='  Soporte 01  ',technician='Técnico de prueba',area='SOPORTE',vehicle_plate='PRUEBA-01',external_technician_id=42)
    assert client.put(url,json=payload).status_code==401
    assert client.put(url,headers=auth,json=payload).status_code==401
    response=client.put(url,headers=admin(),json=payload)
    assert response.status_code==200 and response.json()['display_name']=='Soporte 01'
    device=client.get('/api/v1/devices',headers=admin()).json()[0]
    assert device['technician']==payload['technician'] and device['external_technician_id']==42

def test_profile_cannot_be_rewritten_by_location_or_heartbeat(client):
    auth=credential(client);send(client,auth,[record()])
    client.put('/api/v1/admin/device-profiles/DEVICE_TEST',headers=admin(),json={'technician':'Asignado'})
    send(client,auth,[record(device_model='Another model')])
    client.post('/api/v1/device/status',headers=auth,json=status(device_model='New model'))
    d=client.get('/api/v1/devices',headers=admin()).json()[0]
    assert d['technician']=='Asignado'

def test_profile_validation_and_unknown_device(client):
    assert client.put('/api/v1/admin/device-profiles/UNKNOWN',headers=admin(),json={}).status_code==404
    auth=credential(client);send(client,auth,[record()])
    url='/api/v1/admin/device-profiles/DEVICE_TEST'
    assert client.put(url,headers=admin(),json={'technician':'x'*101}).status_code==422
    assert client.put(url,headers=admin(),json={'external_technician_id':0}).status_code==422
    assert client.put(url,headers=admin(),json={'admin':True}).status_code==422

def test_profile_can_be_cleared_without_deleting_history(client):
    auth=credential(client);send(client,auth,[record()])
    url='/api/v1/admin/device-profiles/DEVICE_TEST'
    client.put(url,headers=admin(),json={'technician':'Prueba','external_technician_id':12})
    assert client.put(url,headers=admin(),json={}).status_code==200
    device=client.get('/api/v1/devices',headers=admin()).json()[0]
    assert device['technician']=='' and device['external_technician_id'] is None
    assert len(client.get('/api/v1/devices/DEVICE_TEST/history',headers=admin()).json()['records'])==1


@pytest.mark.parametrize('length', [11, 12, 32])
def test_admin_token_length_at_startup_and_login(client, monkeypatch, length):
    token = 't' * length
    monkeypatch.setattr(main.settings, 'ADMIN_TOKEN', token)
    if length < 12:
        with pytest.raises(RuntimeError, match='at least 12 characters'):
            with TestClient(main.app):
                pass
        assert client.get('/api/v1/devices', headers=admin()).status_code == 503
    else:
        with TestClient(main.app) as restarted:
            assert restarted.get('/api/v1/devices', headers=admin()).status_code == 200
            assert restarted.get('/api/v1/devices', headers={'Authorization': 'Bearer incorrect'}).status_code == 401
