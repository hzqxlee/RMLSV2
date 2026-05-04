FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY target/rms-backend-*.jar /app/app.jar
EXPOSE 8080
ENV JAVA_OPTS=""
ENTRYPOINT ["sh","-c","exec java $JAVA_OPTS -jar /app/app.jar"]
