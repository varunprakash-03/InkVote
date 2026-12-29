FROM python:3.12-slim
WORKDIR /srv
ENV PYTHONUNBUFFERED=1 PYTHONDONTWRITEBYTECODE=1 DEEPFACE_HOME=/models

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY app ./app
# Bake the models into the image, so startup needs no internet access.
RUN mkdir -p /models && python -c "from app.engine import FaceEngine; FaceEngine(0.5).warm_up()" \
    && useradd --no-create-home appuser && chown -R appuser /models
USER appuser

EXPOSE 8000
HEALTHCHECK --interval=10s --timeout=3s --start-period=90s --retries=5 \
    CMD ["python", "-c", "import urllib.request; urllib.request.urlopen('http://127.0.0.1:8000/health')"]
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
