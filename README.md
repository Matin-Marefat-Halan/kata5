# Kata 5 — Balanceo de carga dinámico con NGINX y Consul

**Asignatura:** Ingeniería de Software 2 — Escuela de Ingeniería Informática (ULPGC)  
**Vídeo explicativo (máx. 7 min):** [Ver vídeo explicativo](AÑADIR_ENLACE_DEL_VIDEO_AQUI)

---

## 1. Objetivo de la entrega

Implementar una arquitectura de microservicios con balanceo de carga dinámico empleando **NGINX** como punto de entrada único y **HashiCorp Consul** como registro de servicios, monitorización de salud (*health checks*) y servidor DNS SRV.

El sistema enruta el tráfico HTTP hacia **dos grupos de réplicas (`upstream`)** independientes en función de la ruta solicitada, permitiendo dar de baja réplicas caídas e incorporar nuevas instancias en caliente sin editar ni recargar la configuración de NGINX.

---

## 2. Requisitos, dependencias y estructura del proyecto

### Entorno y versiones utilizadas
* **Lenguaje y JDK:** Java 25 (OpenJDK 25)
* **Gestor de construcción:** Apache Maven (con `maven-shade-plugin` para generar el *uber-jar*)
* **Contenedores:** Docker & Docker Compose
* **Balanceador de carga:** `nginx:stable`
* **Descubrimiento de servicios:** `hashicorp/consul:2.1.0`
* **Dependencias principales (`fibonacci-service`):** `io.javalin:javalin:7.2.4`, `com.google.code.gson:gson:2.14.0`

### Estructura del repositorio
* **`fibonacci-service/`**: Microservicio REST desarrollado con Javalin.
    * `src/main/java/kata5/Main.java`: Punto de entrada por línea de comandos (`<id> <host> <port> <consulUrl> [serviceName]`).
    * `src/main/java/kata5/Webservice.java`: Implementa los endpoints `GET /` (cálculo de la serie de Fibonacci) y `GET /health`, realiza el autoregistro en Consul mediante `PUT /v1/agent/service/register` y añade las cabeceras de trazabilidad `X-Node` y `X-Service`.
* **`fibonacci-client/`**: Cliente HTTP de pruebas y verificación.
    * `src/main/java/kata5/Main.java`: Envía lotes de peticiones a ambas rutas públicas (o en modo continuo con `--loop`) y contabiliza qué réplica responde a cada solicitud.
* **`load-balancer/`**: Infraestructura Docker y reglas de balanceo.
    * `compose.yaml`: Despliega Consul (puerto `8500`) y NGINX (puerto público `8090` mapeado al `80` interno).
    * `webservice.conf`: Define los dos bloques `upstream` dinámicos (`fibonacci_1` y `fibonacci_2`) con `zone`, `resolver consul:8600 valid=3s;` y `resolve` para descubrimiento DNS SRV.
    * `start.sh`: Script de arranque completo de contenedores y réplicas.
    * `check`: Endpoints de consulta de salud en la API de Consul.

---

## 3. Topología, puertos y correspondencia de servicios

| Ruta pública en NGINX | Bloque `upstream` | Nombre de servicio en Consul | Réplicas configuradas | Puertos internos |
| :--- | :--- | :--- | :--- | :--- |
| `GET /api/v1/fibonacci/?n=<k>` | `fibonacci_1` | `fibonacci_service_v1` | `nodo-a-v1`, `nodo-b-v1` | `8091`, `8092` |
| `GET /api/v2/fibonacci/?n=<k>` | `fibonacci_2` | `fibonacci_service_v2` | `nodo-a-v2`, `nodo-b-v2` | `8093`, `8094` |

* **Punto de entrada público (NGINX):** `http://localhost:8090` (en las repeticiones 1 y 2 se utilizó el puerto `8080`).
* **Consola web y API HTTP de Consul:** `http://localhost:8500`
* **Resolución DNS interna (NGINX -> Consul):** `consul:8600` con caché DNS de `3s` y comprobación HTTP `/health` cada `3s`.
* **Cabeceras de diagnóstico:** Cada respuesta devuelve `X-Node` (identificador de la instancia), `X-Service` (grupo en Consul) y `X-Backend` (`IP:puerto` seleccionado por NGINX).

---

## 4. Instrucciones de compilación, ejecución y prueba

### Paso 1: Compilar el microservicio
Desde la carpeta `fibonacci-service` (o desde el ciclo de vida `package` de Maven en IntelliJ):
```bash
mvn clean package