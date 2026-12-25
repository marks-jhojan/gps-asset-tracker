import os,sys,time,uuid,tempfile
from pathlib import Path
root=Path(__file__).resolve().parents[2]
temporary=tempfile.TemporaryDirectory(prefix='asset-tracker-ui-')
os.environ['DATABASE_URL']='sqlite:///'+str(Path(temporary.name)/'ui-test.db')
os.environ['ADMIN_TOKEN']='UI-TEST-ONLY-'+('x'*40)
sys.path.insert(0,str(root/'backend'))
import main,models,database,schemas,crud
from migrations import migrate
migrate(database.engine)
with database.SessionLocal() as db:
    if not db.get(models.Device,'UI_TEST'):
        rows=[schemas.LocationRecordCreate(uuid=uuid.uuid4(),device_id='UI_TEST',device_model='<img src=x onerror="window.injected=true">',android_version='13',latitude=0.0,longitude=20+i/100000,accuracy=5,battery_level=75,is_charging=False,network_type='WIFI',timestamp=int(time.time()*1000)-3600000+i*1000) for i in range(2305)]
        crud.insert_batch_location_records(db,rows)
import uvicorn
uvicorn.run(main.app,host='127.0.0.1',port=18765,log_level='warning')
