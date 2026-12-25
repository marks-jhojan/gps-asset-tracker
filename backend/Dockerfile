FROM python:3.12-slim
WORKDIR /opt/asset-tracker
COPY backend/requirements.txt ./backend/requirements.txt
RUN pip install --no-cache-dir -r backend/requirements.txt && useradd --create-home tracker
COPY backend/*.py ./backend/
COPY dashboard ./dashboard/
USER tracker
WORKDIR /opt/asset-tracker/backend
EXPOSE 8000
CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000"]
