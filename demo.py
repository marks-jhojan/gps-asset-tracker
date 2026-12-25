"""Servidor local con equipos y recorridos ficticios en una base temporal."""

import math
import os
import secrets
import sys
import tempfile
import time
import uuid
from pathlib import Path

ROOT = Path(__file__).resolve().parent
EQUIPOS = [
    # nombre, tecnico, area, placa, bateria, antiguedad en minutos
    ("Equipo 01", "Persona de ejemplo A", "Soporte", "TEST-001", 82, 0),
    ("Equipo 02", "Persona de ejemplo B", "Entregas", "TEST-002", 47, 0),
    ("Equipo 03", "Persona de ejemplo C", "Entregas", "TEST-003", 12, 45),
]


def crear_datos(db, crud, models, schemas):
    ahora = int(time.time() * 1000)
    for n, (nombre, tecnico, area, placa, bateria, minutos) in enumerate(EQUIPOS, start=1):
        device_id = f"DEMO_{n:02d}"
        comun = dict(device_id=device_id, device_model="Example Device", android_version="14",
                     battery_level=bateria, is_charging=False, network_type="WIFI")
        fin = ahora - minutos * 60_000
        puntos = []
        for i in range(120):
            angulo = 2 * math.pi * i / 120
            # Coordenadas inventadas en el golfo de Guinea, cerca de 0, 0.
            puntos.append(schemas.LocationRecordCreate(
                uuid=uuid.uuid4(), latitude=0.01 * n + 0.004 * math.sin(angulo * n),
                longitude=0.012 * n + 0.006 * math.cos(angulo), accuracy=5, speed=8,
                timestamp=fin - (119 - i) * 30_000, **comun))
        for i in range(0, len(puntos), 100):
            crud.insert_batch_location_records(db, puntos[i:i + 100])
        crud.update_device_status_event(db, schemas.DeviceStatusEventRequest(
            uuid=uuid.uuid4(), status_event="HEARTBEAT", timestamp=fin,
            gps_enabled=True, tracking_enabled=True, **comun))
        db.get(models.Device, device_id).last_seen = fin
        db.add(models.DeviceProfile(device_id=device_id, display_name=nombre,
                                    technician=tecnico, area=area, vehicle_plate=placa))
        db.commit()


def main():
    with tempfile.TemporaryDirectory(prefix="asset-tracker-demo-", ignore_cleanup_errors=True) as carpeta:
        token = secrets.token_urlsafe(16)
        os.environ["DATABASE_URL"] = "sqlite:///" + str(Path(carpeta) / "demo.db")
        os.environ["ADMIN_TOKEN"] = token
        os.environ["OFFLINE_THRESHOLD_SECONDS"] = "1800"
        sys.path.insert(0, str(ROOT / "backend"))
        import crud
        import database
        import main as api
        import models
        import schemas
        import uvicorn
        from migrations import migrate

        migrate(database.engine)
        with database.SessionLocal() as db:
            crear_datos(db, crud, models, schemas)
        print("Panel: http://127.0.0.1:8811/dashboard/")
        print("Credencial temporal:", token, flush=True)
        uvicorn.run(api.app, host="127.0.0.1", port=8811, log_level="warning")
        database.engine.dispose()


if __name__ == "__main__":
    main()
