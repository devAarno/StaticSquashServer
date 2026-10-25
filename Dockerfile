# syntax=docker/dockerfile:1.7

# ============================================================
# Stage 1: build JAR
# ============================================================
FROM maven:3.10.0 AS builder

WORKDIR /build

COPY --link pom.xml ./
COPY --link src ./src

# .m2 and target live in cache mounts => not baked into layers, reused across builds.
# Artifacts are copied to /build/artifacts (outside the cache mount) so they are
# visible to COPY --from in later stages.
RUN --mount=type=cache,id=m2,target=/root/.m2 \
    --mount=type=cache,id=target,target=/build/target \
    mvn -B -C -T 1.5C -ff package \
    && mkdir -p /build/artifacts \
    && cp target/StaticSquashServer.jar /build/artifacts/

# ============================================================
# Stage 2: native image (shares the same cache mounts)
# ============================================================
FROM ghcr.io/graalvm/native-image-community:25i4-muslib-ol10 AS native_builder

# See maven:3.10.0 for details
ENV MAVEN_HOME=/usr/share/maven
COPY --link --from=builder ${MAVEN_HOME} ${MAVEN_HOME}
RUN ln -s ${MAVEN_HOME}/bin/mvn /usr/bin/mvn

WORKDIR /build
COPY --link pom.xml ./
COPY --link src ./src

# No `clean` => incremental build; classes and deps come from the shared cache.
# The native binary is copied to /build/artifacts (outside the cache mount).
RUN --mount=type=cache,id=m2,target=/root/.m2 \
    --mount=type=cache,id=target,target=/build/target \
    mvn -B -C -T 1.5C -ff -P native-image package \
    && mkdir -p /build/artifacts \
    && cp target/StaticSquashServer /build/artifacts/

# ============================================================
# Stage 3: JVM runtime
# ============================================================
FROM gcr.io/distroless/java25:nonroot AS default

EXPOSE 8080

WORKDIR /home/nonroot

USER nonroot:nonroot

COPY --link --from=builder /build/artifacts/StaticSquashServer.jar .

ENTRYPOINT [ "/bin/java", "-jar", "StaticSquashServer.jar" ]

# ============================================================
# Stage 4: native runtime (scratch)
# ============================================================
FROM scratch AS native

EXPOSE 8080

USER 10001:10001

COPY --link --from=native_builder /build/artifacts/StaticSquashServer /staticSquashServer

ENTRYPOINT [ "/staticSquashServer" ]
