import sys
from pathlib import Path

from sqlalchemy import create_engine, func, select
from sqlalchemy.orm import Session

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
sys.path.insert(0, str(Path(__file__).resolve().parents[2]))
import crud
import demo
import models
import schemas
from migrations import migrate


def test_demo_data(tmp_path):
    engine = create_engine("sqlite:///" + str(tmp_path / "demo.db"))
    migrate(engine)
    with Session(engine) as db:
        demo.crear_datos(db, crud, models, schemas)
        assert db.scalar(select(func.count()).select_from(models.LocationRecord)) == 360
        equipos = crud.get_all_devices(db, 1_800_000)
        assert [e["is_online"] for e in equipos] == [True, True, False]
        assert equipos[0]["display_name"] == "Equipo 01"
    engine.dispose()
