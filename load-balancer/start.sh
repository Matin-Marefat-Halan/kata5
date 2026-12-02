#!/usr/bin/env bash
set -e
docker compose up -d --wait
java -jar ../fibonacci-service/target/fibonacci-service-1.0.jar nodo-a-v1 localhost 8091 http://localhost:8500 fibonacci_service_v1 &
java -jar ../fibonacci-service/target/fibonacci-service-1.0.jar nodo-b-v1 localhost 8092 http://localhost:8500 fibonacci_service_v1 &
java -jar ../fibonacci-service/target/fibonacci-service-1.0.jar nodo-a-v2 localhost 8093 http://localhost:8500 fibonacci_service_v2 &
java -jar ../fibonacci-service/target/fibonacci-service-1.0.jar nodo-b-v2 localhost 8094 http://localhost:8500 fibonacci_service_v2 &
wait