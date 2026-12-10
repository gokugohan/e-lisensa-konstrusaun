#!/bin/sh
# Writes the S3 identity from the app's env (S3_ACCESS_KEY / S3_SECRET_KEY), so no key is baked into the image.
set -eu
mkdir -p /etc/seaweedfs
umask 077
cat > /etc/seaweedfs/s3.json <<EOF
{"identities":[{"name":"elisensa","credentials":[{"accessKey":"${S3_ACCESS_KEY}","secretKey":"${S3_SECRET_KEY}"}],
  "actions":["Admin","Read","Write","List","Tagging"]}]}
EOF
exec weed server -dir=/data -ip=127.0.0.1 -ip.bind=127.0.0.1 -volume.max=0 -master.volumeSizeLimitMB=1024 \
  -s3 -s3.ip.bind=0.0.0.0 -s3.port=8333 -s3.config=/etc/seaweedfs/s3.json
