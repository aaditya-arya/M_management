FROM node:22-alpine AS web
WORKDIR /src
RUN apk add --no-cache python3
COPY package*.json ./
RUN npm ci
COPY index.html tsconfig.json vite.config.ts ./
COPY public ./public
COPY scripts/stage-android-download.py ./scripts/stage-android-download.py
COPY web ./web
RUN python3 scripts/stage-android-download.py && npm run build

FROM python:3.14-slim
WORKDIR /app
COPY backend/requirements.lock.txt /app/backend/requirements.lock.txt
RUN pip install --no-cache-dir -r backend/requirements.lock.txt
COPY backend /app/backend
COPY --from=web /src/dist /app/dist
RUN useradd --create-home ledger && mkdir -p /data/evidence && chown -R ledger:ledger /data /app
USER ledger
ENV STORAGE_PATH=/data/evidence DEMO_MODE=false
EXPOSE 8010
CMD ["uvicorn", "backend.app.main:app", "--host", "0.0.0.0", "--port", "8010", "--workers", "1"]
