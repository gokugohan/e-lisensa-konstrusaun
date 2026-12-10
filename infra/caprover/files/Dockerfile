# e-Lisensa document store on CapRover: SeaweedFS S3 (ADR 0036). NEVER public: the CapRover app is not exposed as a web
# app, so only the API reaches it on the internal network (srv-captain--elisensa-files:8333), and S3 needs the key.
# The master, volume and filer ports have no login and listen on the container's own loopback only.
FROM chrislusf/seaweedfs:4.56@sha256:01e431db4f26c46be5c9a038e52931e7a067066b4d1fa3cbf08f720481f8466d
COPY entrypoint.sh /elisensa-entrypoint.sh
RUN sed -i 's/\r$//' /elisensa-entrypoint.sh && chmod +x /elisensa-entrypoint.sh
EXPOSE 8333
ENTRYPOINT ["/elisensa-entrypoint.sh"]
