FROM ubuntu:22.04

RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
       python3 libreoffice-writer libreoffice-impress fonts-liberation fonts-dejavu-core fonts-noto-core \
    && rm -rf /var/lib/apt/lists/*

COPY worker.py /opt/document-converter/worker.py
ENV HOME=/tmp LANG=C.UTF-8
USER 10001:10001
ENTRYPOINT ["python3", "-u", "/opt/document-converter/worker.py"]
