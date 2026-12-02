# Kata 5 — Balanceo de carga dinámico con NGINX y Consul

**Asignatura:** Ingeniería de Software 2 — Escuela de Ingeniería Informática (ULPGC)  
**Vídeo explicativo (máx. 7 min):** [Ver vídeo explicativo] 
https://drive.google.com/file/d/1hTze9kIN9FNUW9qJEPBdY6pqA8Cu6yEs/view?usp=drive_link

---

## 1. Objetivo de la entrega

Implementar una arquitectura de microservicios con balanceo de carga dinámico empleando **NGINX** como punto de entrada único y **HashiCorp Consul** como registro de servicios, monitorización de salud (*health checks*) y servidor DNS SRV.

El sistema enruta el tráfico HTTP hacia **dos grupos de réplicas (`upstream`)** independientes en función de la ruta solicitada, permitiendo dar de baja réplicas caídas e incorporar nuevas instancias en caliente sin editar ni recargar la configuración de NGINX.

---

## 2. Requisitos, dependencias y estructura del proyecto

### Entorno y versiones utilizadas
- **Lenguaje y JDK:** Java 25 (OpenJDK 25)
- **Gestor de construcción:** Apache Maven (con `maven-shade-plugin` para generar el *uber-jar*)
- **Contenedores:** Docker & Docker Compose
- **Balanceador de carga:** `nginx:stable`
- **Descubrimiento de servicios:** `hashicorp/consul:2.1.0`
- **Dependencias principales (`fibonacci-service`):** `io.javalin:javalin:7.2.4`, `com.google.code.gson:gson:2.14.0`

### Estructura del repositorio
- **`fibonacci-service/`**: Microservicio REST desarrollado con Javalin.
    - `src/main/java/kata5/Main.java`: Punto de entrada por línea de comandos (`<id> <host> <port> <consulUrl> [serviceName]`).
    - `src/main/java/kata5/Webservice.java`: Implementa los endpoints `GET /` (cálculo de la serie de Fibonacci) y `GET /health`, realiza el autoregistro en Consul mediante `PUT /v1/agent/service/register` y añade las cabeceras de trazabilidad `X-Node` y `X-Service`.
- **`fibonacci-client/`**: Cliente HTTP de pruebas y verificación.
    - `src/main/java/kata5/Main.java`: Envía lotes de peticiones a ambas rutas públicas (o en modo continuo con `--loop`) y contabiliza qué réplica responde a cada solicitud.
- **`load-balancer/`**: Infraestructura Docker y reglas de balanceo.
    - `compose.yaml`: Despliega Consul (puerto `8500`) y NGINX (puerto público `8090` mapeado al `80` interno).
    - `webservice.conf`: Define los dos bloques `upstream` dinámicos (`fibonacci_1` y `fibonacci_2`) con `zone`, `resolver consul:8600 valid=3s;` y `resolve` para descubrimiento DNS SRV.
    - `start.sh`: Script de arranque completo de contenedores y réplicas.
    - `check`: Endpoints de consulta de salud en la API de Consul.

---

## 3. Topología, puertos y correspondencia de servicios

| Ruta pública en NGINX | Bloque `upstream` | Nombre de servicio en Consul | Réplicas configuradas | Puertos internos |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/fibonacci/?n=<k>` | `fibonacci_1` | `fibonacci_service_v1` | `nodo-a-v1`, `nodo-b-v1` | `8091`, `8092` |
| `GET /api/v2/fibonacci/?n=<k>` | `fibonacci_2` | `fibonacci_service_v2` | `nodo-a-v2`, `nodo-b-v2` | `8093`, `8094` |

- **Punto de entrada público (NGINX):** `http://localhost:8090` (en las repeticiones 1 y 2 se utilizó el puerto `8080`).
- **Consola web y API HTTP de Consul:** `http://localhost:8500`
- **Resolución DNS interna (NGINX -> Consul):** `consul:8600` con caché DNS de `3s` y comprobación HTTP `/health` cada `3s`.
- **Cabeceras de diagnóstico:** Cada respuesta devuelve `X-Node` (identificador de la instancia), `X-Service` (grupo en Consul) y `X-Backend` (`IP:puerto` seleccionado por NGINX).

---

## 4. Instrucciones de compilación, ejecución y prueba

### Paso 1: Compilar el microservicio
Desde la carpeta `fibonacci-service` (o desde el ciclo de vida `package` de Maven en IntelliJ):
```bash
mvn clean package
```
Genera el ejecutable autocontenido `fibonacci-service/target/fibonacci-service-1.0.jar`.

### Paso 2: Levantar Consul y NGINX con Docker Compose
Desde la carpeta `load-balancer`:
```bash
docker compose up -d --wait
```

### Paso 3: Arrancar las 4 réplicas (2 por cada upstream)
Desde la raíz del proyecto `kata5`, ejecutar en terminales separadas:
```bash
java -jar fibonacci-service/target/fibonacci-service-1.0.jar nodo-a-v1 localhost 8091 http://localhost:8500 fibonacci_service_v1
java -jar fibonacci-service/target/fibonacci-service-1.0.jar nodo-b-v1 localhost 8092 http://localhost:8500 fibonacci_service_v1
java -jar fibonacci-service/target/fibonacci-service-1.0.jar nodo-a-v2 localhost 8093 http://localhost:8500 fibonacci_service_v2
java -jar fibonacci-service/target/fibonacci-service-1.0.jar nodo-b-v2 localhost 8094 http://localhost:8500 fibonacci_service_v2
```

### Paso 4: Verificar reparto, caída y alta dinámica
1. **Reparto inicial:** Ejecutar `kata5.Main` en `fibonacci-client`. Envía 10 peticiones a `/api/v1/fibonacci/` y 10 a `/api/v2/fibonacci/`, distribuyendo la carga al 50 % entre las dos réplicas de cada grupo.
2. **Baja de réplica:** Detener `nodo-b-v1` (`Ctrl + C`). Tras esperar ~6 segundos (intervalo de *health check* más TTL DNS de 3 s), volver a ejecutar el cliente: `/api/v1/fibonacci/` redirige el 100 % del tráfico a `nodo-a-v1` sin errores, mientras `/api/v2/fibonacci/` continúa repartiendo entre `nodo-a-v2` y `nodo-b-v2`.
3. **Alta de réplica en caliente:** Incorporar una tercera réplica en el puerto `8095` sin modificar ni reiniciar NGINX:
   ```bash
   java -jar fibonacci-service/target/fibonacci-service-1.0.jar nodo-c-v1 localhost 8095 http://localhost:8500 fibonacci_service_v1
   ```
   Tras ~6 segundos, `nodo-c-v1` entra automáticamente en rotación compartiendo el tráfico de `v1` con `nodo-a-v1`.

---

## 5. Registro de repeticiones

El historial de commits del repositorio refleja tres ejecuciones completas con variaciones de configuración:

1. **Repetición 1 (`Commit 1`):** Despliegue base con NGINX en el puerto público `8080` y réplicas `f1-v1`, `f2-v1` (puertos `8081-8082`) y `f1-v2`, `f2-v2` (puertos `8083-8084`). Verificación de reparto, baja de `f2-v1` y alta de `f3-v1` (`8085`).
2. **Repetición 2 (`Commit 2`):** Variación de los identificadores de las réplicas (`nodo-a-v1`, `nodo-b-v1`, `nodo-a-v2`, `nodo-b-v2`) y desplazamiento de sus puertos internos al rango `8091-8094`.
3. **Repetición 3 (`Commit 3`):** Variación del puerto público de NGINX en `compose.yaml` del `8080` al `8090`, actualización del cliente y verificación completa junto con la documentación final.

---

## 6. Salida de verificación del cliente

```text
=== Probando ruta http://localhost:8090/api/v1/fibonacci/ ===
[/api/v1/fibonacci/] Node: nodo-a-v1  | Service: fibonacci_service_v1 | Backend: 192.168.65.254:8091        | Body: [0,1,1,2,3,5,8,13,21,34]
[/api/v1/fibonacci/] Node: nodo-b-v1  | Service: fibonacci_service_v1 | Backend: 192.168.65.254:8092        | Body: [0,1,1,2,3,5,8,13,21,34]

=== Probando ruta http://localhost:8090/api/v2/fibonacci/ ===
[/api/v2/fibonacci/] Node: nodo-a-v2  | Service: fibonacci_service_v2 | Backend: 192.168.65.254:8093        | Body: [0,1,1,2,3,5,8,13,21,34]
[/api/v2/fibonacci/] Node: nodo-b-v2  | Service: fibonacci_service_v2 | Backend: 192.168.65.254:8094        | Body: [0,1,1,2,3,5,8,13,21]

=== Resumen de reparto por réplica ===
  fibonacci_service_v1 (nodo-a-v1) -> 5 peticiones
  fibonacci_service_v1 (nodo-b-v1) -> 5 peticiones
  fibonacci_service_v2 (nodo-a-v2) -> 5 peticiones
  fibonacci_service_v2 (nodo-b-v2) -> 5 peticiones
```

---

## 7. Capturas de evidencia

### Servicios registrados y saludables en Consul
![Servicios en Consul](docs/consul-services.png)

### Reparto inicial entre réplicas en el puerto 8090
![Reparto inicial](docs/reparto-inicial.png)

### Tolerancia a fallos tras detener una réplica
![Caída de réplica](docs/caida-replica.png)

### Escalado dinámico al incorporar nodo-c-v1 en el puerto 8095
![Alta de réplica](docs/alta-replica.png)