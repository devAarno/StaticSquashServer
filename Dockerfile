FROM maven:3.10.0 AS casual_builder

WORKDIR /build

COPY ./pom.xml ./
COPY ./src ./src

RUN mvn -B -C -T 1.5C -ff -Dmaven.repo.local=.m2 clean package

# -----------------------------------

FROM ghcr.io/graalvm/native-image-community:25i4-muslib-ol10 AS native_builder

# See maven:3.10.0 for details
ENV MAVEN_HOME=/usr/share/maven
COPY --from=casual_builder ${MAVEN_HOME} ${MAVEN_HOME}
RUN ln -s ${MAVEN_HOME}/bin/mvn /usr/bin/mvn


COPY --from=casual_builder /build /build
WORKDIR /build

ENV X_NATIVE_IMAGE_BUILD_ARGS="-H:CCompilerOption=-D_GNU_SOURCE --static --libc=musl"
RUN mvn -B -C -T 1.5C -ff -Dmaven.repo.local=.m2 -P native-image clean package



# -----------------------------------

FROM gcr.io/distroless/java25:nonroot AS default

EXPOSE 8080

WORKDIR /home/nonroot

COPY --from=casual_builder /build/target/StaticSquashServer.jar .

ENTRYPOINT [ "/bin/java", "-jar", "StaticSquashServer.jar" ]

# -----------------------------------

FROM scratch AS native

EXPOSE 8080

COPY --from=native_builder /build/target/StaticSquashServer /staticSquashServer

ENTRYPOINT [ "/staticSquashServer" ]
