#!/usr/bin/env bash
set -e
docker compose up -d --wait
java -jar ../fibonacci-service/target/fibonacci-service-1.0.jar f1-v1 localhost 8081 http://localhost:8500 fibonacci_service_v1 &
java -jar ../fibonacci-service/target/fibonacci-service-1.0.jar f2-v1 localhost 8082 http://localhost:8500 fibonacci_service_v1 &
java -jar ../fibonacci-service/target/fibonacci-service-1.0.jar f1-v2 localhost 8083 http://localhost:8500 fibonacci_service_v2 &
java -jar ../fibonacci-service/target/fibonacci-service-1.0.jar f2-v2 localhost 8084 http://localhost:8500 fibonacci_service_v2 &
wait