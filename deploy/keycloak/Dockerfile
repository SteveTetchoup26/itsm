# syntax=docker/dockerfile:1

# Keycloak for production (ADR-011): the official image, plus the Oracle JDBC driver that Keycloak
# does not ship ("Configuring the database"). Local development and the pipeline keep the official
# image in development mode (ADR-007).

# ---- Build stage: adds the driver and optimises the server for Oracle (kc.sh build).
FROM quay.io/keycloak/keycloak:26.8.4-2 AS build
# Version recommended by the Keycloak documentation; Dependabot does not follow it: review it at
# each Keycloak upgrade. The SHA-256 is checked at every build (the SHA-1 published by Maven
# Central was compared on 2026-12-25). Readable by the keycloak user (a download is 600 by default).
ADD --chmod=644 \
    --checksum=sha256:17ad1c2d5242432cc4db9e2a7f67762bc8a4086cbcb3cd81f6ffaa2a510c41d8 \
    https://repo1.maven.org/maven2/com/oracle/database/jdbc/ojdbc17/23.26.3.0.0/ojdbc17-23.26.3.0.0.jar \
    /opt/keycloak/providers/ojdbc17.jar
ADD --chmod=644 \
    --checksum=sha256:f1583639ab751194b36c36a385ebf3c61655786c059f759066ec91b2e8924ae5 \
    https://repo1.maven.org/maven2/com/oracle/database/nls/orai18n/23.26.3.0.0/orai18n-23.26.3.0.0.jar \
    /opt/keycloak/providers/orai18n.jar
# Build-time options, fixed in the image: started later with "start --optimized".
ENV KC_DB=oracle \
    KC_HEALTH_ENABLED=true
RUN /opt/keycloak/bin/kc.sh build

# ---- Runtime stage: the same base, with the optimised server only.
FROM quay.io/keycloak/keycloak:26.8.4-2
COPY --from=build /opt/keycloak/ /opt/keycloak/
ENTRYPOINT ["/opt/keycloak/bin/kc.sh"]
CMD ["start", "--optimized"]
