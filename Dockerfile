FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src/java src/java
COPY web web
RUN mvn -B -ntp package

FROM tomcat:10.1-jre21-temurin
COPY --from=build /build/target/el-batan.war /usr/local/tomcat/webapps/ROOT.war
COPY --chmod=755 ops/crear-usuario.sh /usr/local/bin/crear-usuario
RUN mkdir -p /var/lib/el-batan/imagenes \
    && chown -R 10001:10001 /var/lib/el-batan /usr/local/tomcat/logs /usr/local/tomcat/temp /usr/local/tomcat/webapps /usr/local/tomcat/work
ENV UPLOAD_DIR=/var/lib/el-batan/imagenes TZ=America/Lima
USER 10001:10001
