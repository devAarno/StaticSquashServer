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
# maven:3.10.3-eclipse-temurin-25-alpine
FROM maven@sha256:2269dc30d42b130864c97d03a09db6afb2126440eda1338b51b064cf2a717909 AS maven_release

FROM maven_release AS jar_builder
WORKDIR /build

# .m2 and target live in cache mounts => not baked into layers, reused across builds.
# Artifacts are copied to /build/artifacts (outside the cache mount) so they are
# visible to COPY --from in later stages.
RUN --mount=type=bind,source=pom.xml,target=/build/pom.xml \
    --mount=type=bind,source=src,target=/build/src \
    --mount=type=cache,sharing=locked,id=m2,target=/root/.m2 \
    --mount=type=cache,sharing=locked,id=target,target=/build/target \
    mvn -B -C -T 1.5C -ff package \
    && mkdir -p /build/artifacts \
    && cp target/StaticSquashServer.jar /build/artifacts/

# ============================================================
# Stage 2: native image (shares the same cache mounts)
# ============================================================
# ghcr.io/graalvm/native-image-community:25i6-muslib-ol10
FROM ghcr.io/graalvm/native-image-community@sha256:aa91a38081da1af98abc5a12037ab50151d7d8ac5e2fff86ae5da727b2452298 AS native_builder

# See maven:3.10.3 for details
ENV MAVEN_HOME=/usr/share/maven
COPY --link --from=maven_release ${MAVEN_HOME} ${MAVEN_HOME}
RUN ln -s ${MAVEN_HOME}/bin/mvn /usr/bin/mvn

WORKDIR /build

# No `clean` => incremental build; classes and deps come from the shared cache.
# The native binary is copied to /build/artifacts (outside the cache mount).
RUN --mount=type=bind,source=pom.xml,target=/build/pom.xml \
    --mount=type=bind,source=src,target=/build/src \
    --mount=type=tmpfs,size=1m,target=/build/src/main/resources/META-INF/native-image/ru/devaarno/staticsquashserver/static-squash-server \
    --mount=type=cache,sharing=locked,id=m2,target=/root/.m2 \
    --mount=type=cache,sharing=locked,id=target,target=/build/target \
    mvn -B -C -T 1.5C -ff -P native-image package \
    && mkdir -p /build/artifacts \
    && cp target/StaticSquashServer /build/artifacts/

# ============================================================
# Stage 3: JVM runtime
# ============================================================
# gcr.io/distroless/java25:nonroot
FROM gcr.io/distroless/java25@sha256:1824306a43ade0e23658a606e8b6bd4422778a5e5d437cfc7c4035dce32396ca AS default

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

COPY --link --from=jar_builder /build/artifacts/StaticSquashServer.jar .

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
