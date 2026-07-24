
# MQTT + GridDB Real-Time Pipeline 

Companion project for **"Building an MQTT Data Pipeline with Eclipse Mosquitto and GridDB"**.

This project demonstrates a complete IoT data pipeline using three containers:

- **Eclipse Mosquitto** — MQTT message broker
- **GridDB** — time-series database for sensor telemetry storage
- **Java application** — simulates IoT devices, publishes MQTT messages, subscribes to sensor topics, stores readings in GridDB, and runs analytics

The complete flow:

```

IoT Device Simulator
|
v
MQTT Publisher
|
v
Eclipse Mosquitto Broker
|
v
MQTT Subscriber
|
v
GridDB TimeSeries Storage
|
v
Time-Series Analytics

````

---

## Prerequisites

Before running the demo, install:

- Docker Desktop
- Docker Compose
- Git

For Windows users:

- Docker Desktop with the **WSL2 backend** enabled is recommended.

No local GridDB or MQTT broker installation is required. Both services run inside the Docker Compose environment.

---

## Running the Demo

Clone the repository and start the complete pipeline:

```powershell
cd griddb-mqtt-pipeline
docker compose up --build
````

The application starts:

1. Eclipse Mosquitto MQTT broker
2. GridDB server
3. Java MQTT publisher/subscriber application

The pipeline continues running until manually stopped.

---

## What It Does

### 1. Simulated IoT Devices

Three simulated devices (`MqttDevicePublisher`) generate sensor readings every 3 seconds.

Each device publishes JSON telemetry messages to its own MQTT topic:

```
sensors/<deviceId>/readings
```

Example:

```json
{
  "deviceId": "factory_floor_sensor_01",
  "temperature": 26.4,
  "humidity": 55.8
}
```

---

### 2. MQTT Subscriber Bridge

`MqttGridDbSubscriber` subscribes using an MQTT wildcard:

```
sensors/+/readings
```

This allows the subscriber to receive messages from all devices without knowing the device list in advance.

Each incoming message is:

1. Received from Mosquitto
2. Parsed using Jackson `ObjectMapper`
3. Converted into a GridDB row model
4. Stored in a GridDB `TimeSeries` container

---

### 3. GridDB Time-Series Storage

Sensor measurements are stored using GridDB's `TimeSeries` containers.

Each reading contains:

* Timestamp
* Device ID
* Temperature
* Humidity

GridDB provides efficient storage and querying for high-frequency time-series data.

---

### 4. Analytics

Every 30 seconds, the application queries recent data and prints:

* Five-minute average temperature
* Number of readings collected per device

Example:

```
--- Analytics summary ---

factory_floor_sensor_01 | avg temp (last 5 min) = 27.31 | readings = 10
factory_floor_sensor_02 | avg temp (last 5 min) = 23.82 | readings = 10
warehouse_sensor_01     | avg temp (last 5 min) = 18.44 | readings = 10
```

---

## Project Layout

```
griddb-mqtt-pipeline\
│
├── blog\
│   └── griddb-mqtt-blog.md
│
├── images\
│   ├── mqtt-pipeline-architecture.svg
│   └── mqtt-pipeline-terminal.png
│
├── app\
│   ├── Dockerfile
│   ├── pom.xml
│   └── src\
│       └── main\
│           └── java\
│               └── com\
│                   └── example\
│                       └── griddb\
│                           ├── Main.java
│                           ├── GridDbConnection.java
│                           ├── SensorReading.java
│                           ├── MqttDevicePublisher.java
│                           ├── MqttGridDbSubscriber.java
│                           └── Analytics.java
│
├── mosquitto\
│   └── mosquitto.conf
│
├── docker-compose.yml
├── README.md
└── terminal-output.txt
```

---

## Architecture Components

| Component              | Responsibility                                          |
| ---------------------- | ------------------------------------------------------- |
| `MqttDevicePublisher`  | Simulates IoT sensors and publishes MQTT messages       |
| Eclipse Mosquitto      | Routes MQTT messages between publishers and subscribers |
| `MqttGridDbSubscriber` | Receives MQTT telemetry and writes data into GridDB     |
| GridDB                 | Stores time-series sensor measurements                  |
| `Analytics`            | Calculates rolling summaries from stored data           |

---

## Configuration Notes

### Mosquitto

The demo uses:

```conf
listener 1883
allow_anonymous true
```

This configuration is suitable for a local Docker demonstration.

For production deployments:

* Enable authentication
* Configure TLS encryption
* Restrict broker access
* Use appropriate MQTT security policies

---

### GridDB Container Strategy

For this demonstration, each device is mapped to its own GridDB `TimeSeries` container.

For larger deployments with thousands of devices, applications may also consider using shared containers with device identifiers stored as columns depending on query patterns and operational requirements.

---

## Implementation Notes

* The subscriber uses Jackson (`ObjectMapper`) to deserialize MQTT JSON payloads.

* `MqttReadingPayload` is kept separate from `SensorReading` because the two classes serve different purposes:

  * MQTT payload structure
  * GridDB row mapping

* The application uses distinct Docker resources:

```
griddb-server-mqtt
griddb-mqtt-app
pipeline-net
```

This allows the demo to run alongside other GridDB examples without naming conflicts.

---

## Monitoring Considerations

A production IoT pipeline would typically monitor:

* MQTT messages received per second
* Successful GridDB writes
* Failed writes
* Subscriber reconnect events
* Broker availability
* Data ingestion latency

These operational metrics are outside the scope of this demonstration, which focuses on the core MQTT-to-GridDB data path.

---

## Stopping the Demo

Stop all containers:

```powershell
docker compose down
```

---

## Related Article

This repository accompanies:

**Building a Real-Time MQTT Data Pipeline with Eclipse Mosquitto and GridDB for Industrial IoT**

The article explains the complete architecture, MQTT communication model, GridDB integration, and analytics workflow.

---

## License

This project is provided as a demonstration example for educational and development purposes.

