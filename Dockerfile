FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
RUN bash ./build.sh

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/out ./out
ENV PORT=8080
EXPOSE 8080
CMD ["sh", "-c", "java -Dfile.encoding=UTF-8 -cp out com.luduran.robidojo.Main"]
