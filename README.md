# Seguimiento GPS de equipos

*[English version](README.en.md)*

Sistema para ver en un mapa dónde están los equipos asignados a técnicos y vehículos, con historial de recorridos. Funciona aunque el teléfono pierda la conexión: guarda las posiciones y las envía después.

![Panel con datos ficticios](docs/panel.png)

## Arquitectura

```text
App Android ──HTTPS──▶ API FastAPI ──▶ SQLite o PostgreSQL
 (Kotlin, Room)            │
                           └──▶ Panel web (Leaflet)
```

- **`app/`**: servicio visible de ubicación, cola local en Room y envío con WorkManager. Android 8 o superior.
- **`backend/`**: recibe posiciones por lotes sin duplicarlas y valida cada campo. Cada dispositivo tiene su credencial, que se puede revocar; en la base solo se guarda su hash.
- **`dashboard/`**: mapa, reproducción de recorridos, filtros, exportación a CSV y asignación de técnico y vehículo.

## Probarlo sin teléfono

```bash
python -m venv backend/.venv
backend/.venv/Scripts/python -m pip install -r backend/requirements-dev.txt   # en Linux: backend/.venv/bin/python
backend/.venv/Scripts/python demo.py
```

Abre la dirección que aparece y entra con la credencial temporal. La demostración usa tres equipos y recorridos inventados, y borra su base al cerrarse con Ctrl+C.

## Instalarlo

```bash
backend/.venv/Scripts/python backend/setup.py     # crea backend/.env con credenciales aleatorias
backend/.venv/Scripts/python run_server.py
```

El panel queda en `http://localhost:8810/dashboard/`. La configuración está descrita en `backend/.env.example`. También hay un `docker-compose.yml` con PostgreSQL en `backend/`.

Compila la app con Android Studio y JDK 17 o 21. Genera la credencial del dispositivo desde el panel y escríbela en la app junto con la dirección del servidor.

## Qué está probado

- API: pasan 26 pruebas.
- Panel: pasa la prueba en navegador de acceso, historial de 2305 posiciones, CSV, reproducción, filtros y textos maliciosos.
- App: compila y pasan sus 7 pruebas unitarias. Las pruebas instrumentadas solo se compilaron.
- En esta versión no se probó en un teléfono real, con Docker ni con PostgreSQL.

## Limitaciones

Fuera de una red de pruebas hace falta HTTPS. Hay una sola credencial de administración, sin usuarios ni roles, y no hay borrado automático del historial.

## Privacidad

La ubicación de una persona es un dato personal. Infórmale, obtén una base legal para seguir su equipo, limita el horario y borra el historial que no necesites.

## Licencia

[MIT](LICENSE). Leaflet conserva su licencia BSD-2-Clause en `dashboard/vendor/LICENSE`. Los mapas son de © colaboradores de OpenStreetMap.
