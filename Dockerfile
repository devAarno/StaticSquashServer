# syntax=docker/dockerfile:1.7

ARG TITLE="Static Squash Server"
ARG DESC="Lightweight web server for viewing static content from compressed archives"
ARG VERSION="0.0.3-SNAPSHOT"
ARG LIC="AGPL-3.0"
ARG GITHUB="https://github.com/devAarno/StaticSquashServer"
ARG AUTHOR="Parkhomenko Stanislav"

# ============================================================
# Stage 1: build JAR
# ============================================================
# maven:3.10.0-eclipse-temurin-27-alpine
FROM maven@sha256:2b0bcb107f5bc92806b77ec1e5179a1fdee9f57811e252e67db94168c2661942 AS builder

WORKDIR /build

# .m2 and target live in cache mounts => not baked into layers, reused across builds.
# Artifacts are copied to /build/artifacts (outside the cache mount) so they are
# visible to COPY --from in later stages.
RUN --mount=type=bind,source=pom.xml,target=/build/pom.xml \
    --mount=type=bind,source=src,target=/build/src \
    --mount=type=cache,id=m2,target=/root/.m2 \
    --mount=type=cache,id=target,target=/build/target \
    mvn -B -C -T 1.5C -ff package \
    && mkdir -p /build/artifacts \
    && cp target/StaticSquashServer.jar /build/artifacts/

# ============================================================
# Stage 2: native image (shares the same cache mounts)
# ============================================================
# ghcr.io/graalvm/native-image-community:25i4-muslib-ol10
FROM ghcr.io/graalvm/native-image-community@sha256:d5d1ae65e57ada8e2eb703ca3e6bdb86896d4a9c595645e74e762a5f564255a1 AS native_builder

# See maven:3.10.0 for details
ENV MAVEN_HOME=/usr/share/maven
COPY --link --from=builder ${MAVEN_HOME} ${MAVEN_HOME}
RUN ln -s ${MAVEN_HOME}/bin/mvn /usr/bin/mvn

WORKDIR /build

# No `clean` => incremental build; classes and deps come from the shared cache.
# The native binary is copied to /build/artifacts (outside the cache mount).
RUN --mount=type=bind,source=pom.xml,target=/build/pom.xml \
    --mount=type=bind,source=src,target=/build/src \
    --mount=type=tmpfs,size=1m,target=/build/src/main/resources/META-INF/native-image/ru/devaarno/staticsquashserver/static-squash-server \
    --mount=type=cache,id=m2,target=/root/.m2 \
    --mount=type=cache,id=target,target=/build/target \
    mvn -B -C -T 1.5C -ff -P native-image package \
    && mkdir -p /build/artifacts \
    && cp target/StaticSquashServer /build/artifacts/

# ============================================================
# Stage 3: JVM runtime
# ============================================================
# gcr.io/distroless/java25:nonroot
FROM gcr.io/distroless/java25@sha256:5d3177252775d4b01603470fe21c015393019089904f68724bd37242e4bc6e6d AS default

ARG TITLE
ARG DESC
ARG VERSION
ARG LIC
ARG GITHUB
ARG AUTHOR

LABEL org.opencontainers.image.title=${TITLE} \
      org.opencontainers.image.description=${DESC} \
      org.opencontainers.image.version=${VERSION} \
      org.opencontainers.image.licenses=${LIC} \
      org.opencontainers.image.authors=${AUTHOR} \
      org.opencontainers.image.source=${GITHUB} \
      maintainer=${AUTHOR}

EXPOSE 8080

WORKDIR /home/nonroot

USER nonroot:nonroot

COPY --link --from=builder /build/artifacts/StaticSquashServer.jar .

ENTRYPOINT [ "/bin/java", "-jar", "StaticSquashServer.jar" ]

# ============================================================
# Stage 4: native runtime (scratch)
# ============================================================
FROM scratch AS native

ARG TITLE
ARG DESC
ARG VERSION
ARG LIC
ARG GITHUB
ARG AUTHOR

LABEL org.opencontainers.image.title=${TITLE} \
      org.opencontainers.image.description=${DESC} \
      org.opencontainers.image.version=${VERSION} \
      org.opencontainers.image.licenses=${LIC} \
      org.opencontainers.image.authors=${AUTHOR} \
      org.opencontainers.image.source=${GITHUB} \
      maintainer=${AUTHOR}

EXPOSE 8080

USER 10001:10001

COPY --link --from=native_builder /build/artifacts/StaticSquashServer /staticSquashServer

ENTRYPOINT [ "/staticSquashServer" ]
