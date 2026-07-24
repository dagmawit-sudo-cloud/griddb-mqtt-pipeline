# Building a Real-Time MQTT Data Pipeline with Eclipse Mosquitto and GridDB for Industrial IoT


Many IoT tutorials start by generating simulated sensor data directly inside an application. While this approach is useful for learning database APIs, it skips an important part of real world deployments.
In real systems devices usually talk to each other through a message broker instead of writing directly to the database. This article will show the pipeline from a simulated IoT device through an MQTT broker into GridDB.

MQTT is a lightweight publish/subscribe protocol designed for constrained devices, unreliable networks, and many-to-one communication patterns. This has made it one of the most widely adopted messaging protocols for IoT deployments. [GridDB](https://www.griddb.net/en/) is an open-source distributed NoSQL database built for the other half of that problem storing and querying the high-frequency time-series data those devices produce. 


## Why MQTT for IoT?


In contrast to HTTP, which requires devices to initiate each request, MQTT uses a lightweight publish/subscribe model. Devices publish sensor data to topics, and applications subscribe to relevant topics. 


The application receiving the data does not need to be tightly coupled to the sensor itself. Other services can subscribe to the same topic later for monitoring, alerts, or analytics without requiring changes to the device.

This is particularly useful in IoT environments, where the number of devices can grow over time. MQTT handles the messaging layer, while GridDB can be used to store and query the resulting time-series data.




## What you'll learn

In this tutorial, you will learn how to:

- Run Mosquitto and GridDB with Docker Compose
- Publish sensor data using Eclipse Paho in Java
- Build a Java bridge that forwards MQTT messages into GridDB
- Run time-based analytics on the stored data


**Estimated completion time:** 20–25 minutes.

## Prerequisites

- **Docker** and **Docker Compose** 
- **Java 17** and **Maven** — only needed if you want to build or modify the Java app outside of Docker; the provided `Dockerfile` handles both automatically if you're just running the project
- **Git**, to clone the project repository


The example runs the MQTT broker, GridDB, and Java application in containers, so you do not need to install Mosquitto or GridDB directly on your host machine.

## Project structure

The project is organized as follows:

```
griddb-mqtt-pipeline/
├── docker-compose.yml
├── mosquitto/
│   └── mosquitto.conf
└── app/
    ├── Dockerfile
    ├── pom.xml
    └── src/main/java/com/example/griddb/
        ├── Main.java
        ├── GridDbConnection.java
        ├── SensorReading.java
        ├── MqttDevicePublisher.java
        ├── MqttGridDbSubscriber.java
        └── Analytics.java
```

`MqttDevicePublisher` simulates the behavior of a real IoT device; `MqttGridDbSubscriber` receives the MQTT messages and passes them into GridDB. 
The remaining classes handle the GridDB connection, data model, and analytics.

This structure can also be adapted for real hardware. The simulated publisher can be replaced by an actual device that publishes sensor readings to the same MQTT broker.

## The pipeline



![MQTT to GridDB pipeline architecture diagram](../images/mqtt-pipeline-architecture.svg)

Three containers make up this setup: MQTT as the broker, GridDB as the store, and one Java app that plays both the simulated-device role and the subscriber role, so the whole pipeline can be exercised without separate physical hardware or a second deployment target.


## Setting up the broker


The Eclipse Mosquitto container uses a configuration file that enables MQTT connections on port 1883:

```
listener 1883
allow_anonymous true
```

This is mounted into the container via `docker-compose.yml`. `allow_anonymous true` is fine for a private Docker network on your own machine; it is not something to carry into a broker reachable from anywhere else.

## Modeling a sensor reading

The Java application stores each measurement using a simple row model:


```java
public class SensorReading {
    @RowKey Date timestamp;
    String deviceId;
    double temperature;
    double humidity;
}
```

## Publishing: simulating a device

A real sensor would run its own embedded MQTT client; this class does the same thing from inside the demo so the pipeline can be exercised without physical hardware. It uses the Eclipse Paho client, the standard Java MQTT library:

```java
public class MqttDevicePublisher implements Runnable {

    private final String brokerUrl;
    private final String deviceId;
    private final double baseTemp;

    // constructor omitted

    @Override
    public void run() {
        try {
            MqttClient client = new MqttClient(brokerUrl, "publisher-" + deviceId, new MemoryPersistence());
            MqttConnectOptions options = new MqttConnectOptions();
            options.setCleanSession(true);
            options.setAutomaticReconnect(true);
            client.connect(options);

            String topic = "sensors/" + deviceId + "/readings";
            Random random = new Random();

            while (!Thread.currentThread().isInterrupted()) {
                double temperature = baseTemp + random.nextDouble() * 8;
                double humidity = 40 + random.nextDouble() * 20;

                String payload = String.format(
                        "{\"deviceId\":\"%s\",\"temperature\":%.2f,\"humidity\":%.2f}",
                        deviceId, temperature, humidity);

                MqttMessage message = new MqttMessage(payload.getBytes(StandardCharsets.UTF_8));
                message.setQos(1);
                client.publish(topic, message);

                Thread.sleep(3000);
            }
        } catch (MqttException e) {
            System.out.println("Publisher error for " + deviceId + ": " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
```

Each simulated device gets its own MQTT topic (`sensors/<deviceId>/readings`) and its own `MqttClient` instance with a unique client ID — matching how independent physical devices would actually connect.

`message.setQos(1)` deserves a callout: QoS 1 provides at-least-once delivery, making it a practical default for sensor telemetry where occasional duplicate messages are easier to handle than lost measurements. QoS 0 (fire-and-forget) risks silently dropping readings on a flaky connection; QoS 2 (exactly-once) adds a four-way handshake overhead that's rarely worth it for a value that gets superseded by a new reading a few seconds later anyway.

This example deliberately does not publish retained messages (`message.setRetained()` is never called). A retained message would be held by the broker and immediately delivered to any new subscriber the moment it connects — useful for a "last known state" value, but wrong here, since a newly connected subscriber should wait for the next live reading rather than replay a stale one from whenever the previous session ended.

## Subscribing: the bridge into GridDB

The subscriber connects the MQTT messaging layer to GridDB. It subscribes once, using a wildcard that covers every device's topic, and writes each incoming message straight into that device's GridDB container:

```java
public class MqttGridDbSubscriber {

    private final GridStore store;
    private final ObjectMapper mapper = new ObjectMapper();

    public void start(String brokerUrl) throws MqttException {
        MqttClient client = new MqttClient(brokerUrl, "griddb-subscriber", new MemoryPersistence());
        MqttConnectOptions options = new MqttConnectOptions();
        options.setCleanSession(true);
        options.setAutomaticReconnect(true);

        client.setCallback(new MqttCallback() {
            @Override
            public void connectionLost(Throwable cause) {
                System.out.println("MQTT connection lost: " + cause.getMessage());
            }

            @Override
            public void messageArrived(String topic, MqttMessage message) {
                String payload = new String(message.getPayload());
                try {
                    handleMessage(payload);
                } catch (Exception e) {
                    System.out.println("Failed to process message: " + e.getMessage());
                }
            }

            @Override
            public void deliveryComplete(IMqttDeliveryToken token) {
                // No-op: this subscriber only consumes messages.
            }
        });

        client.connect(options);
        client.subscribe("sensors/+/readings");
    }

    private void handleMessage(String jsonPayload) throws Exception {
        MqttReadingPayload payload = mapper.readValue(jsonPayload, MqttReadingPayload.class);

        SensorReading reading = new SensorReading();
        reading.timestamp = new Date();
        reading.deviceId = payload.deviceId;
        reading.temperature = payload.temperature;
        reading.humidity = payload.humidity;

        TimeSeries<SensorReading> ts = store.putTimeSeries(payload.deviceId, SensorReading.class);
        ts.append(reading);
    }
}
```

A small DTO carries the deserialized fields, kept separate from `SensorReading` since that class is shaped for GridDB's row mapping (the `@RowKey` annotation), not JSON:

```java
public class MqttReadingPayload {
    public String deviceId;
    public double temperature;
    public double humidity;
}
```

Two details worth calling out. First, the `+` wildcard in `sensors/+/readings` is what lets one subscription cover every device without knowing the fleet size up front — a new device publishing to `sensors/factory_floor_sensor_03/readings` starts flowing into GridDB with zero code changes, since `putTimeSeries()` creates its container on first use. Second, using Jackson's `ObjectMapper` here instead of hand-rolled string parsing means a malformed or unexpected payload from a real device throws a clear deserialization exception rather than silently producing garbage values — the kind of robustness that matters the moment messages are coming from varied real-world hardware instead of a publisher your own code wrote.

## Why GridDB fits this pipeline

MQTT handles message delivery between devices and backend services, with the selected QoS level determining the delivery guarantees, while GridDB is responsible for efficiently storing and querying the resulting telemetry.

GridDB's `TimeSeries` containers naturally organize timestamped sensor readings, and its Java API allows subscribers to append new measurements with minimal overhead. Built-in aggregation functions also make it straightforward to compute rolling averages, counts, minimums, and maximums directly from stored data, without hand-rolling that logic in application code.

This combination allows MQTT to focus on communication while GridDB focuses on long-term storage and analytics.

## Closing the loop with analytics

The final stage of the pipeline demonstrates that incoming MQTT telemetry is immediately available for time-series analytics. GridDB's aggregation functions make it straightforward to calculate rolling averages, counts, and other summary statistics directly from stored data

```java
public class Analytics {

    public static void printSummary(GridStore store, String deviceId) throws GSException {
        TimeSeries<SensorReading> ts = store.putTimeSeries(deviceId, SensorReading.class);
        Date now = TimestampUtils.current();
        Date fiveMinutesAgo = TimestampUtils.add(now, -5, TimeUnit.MINUTE);

        AggregationResult avg = ts.aggregate(fiveMinutesAgo, now, "temperature", Aggregation.AVERAGE);
        AggregationResult count = ts.aggregate(fiveMinutesAgo, now, "temperature", Aggregation.COUNT);

        if (avg != null && count != null) {
            System.out.printf("%s | avg temp (last 5 min) = %.2f | readings = %d%n",
                    deviceId, avg.getDouble(), count.getDouble().longValue());
        }
    }
}
```

## Putting it together

```java
public class Main {
    public static void main(String[] args) throws Exception {
        String brokerUrl = envOrDefault("MQTT_BROKER_URL", "tcp://localhost:1883");
        GridStore store = GridDbConnection.connect();

        MqttGridDbSubscriber subscriber = new MqttGridDbSubscriber(store);
        subscriber.start(brokerUrl);

        String[] deviceIds = {"factory_floor_sensor_01", "factory_floor_sensor_02", "warehouse_sensor_01"};
        double[] baseTemps = {24.0, 20.0, 15.0};

        for (int i = 0; i < deviceIds.length; i++) {
            Thread t = new Thread(new MqttDevicePublisher(brokerUrl, deviceIds[i], baseTemps[i]));
            t.setDaemon(true);
            t.start();
        }

        while (true) {
            Thread.sleep(30000);
            System.out.println("\n--- Analytics summary ---");
            for (String deviceId : deviceIds) {
                Analytics.printSummary(store, deviceId);
            }
        }
    }
}
```

The subscriber starts first, deliberately, so it's already listening before any simulated device publishes its first reading.

## Running it

Clone the repository:

```bash
git clone https://github.com/dagmawit-sudo-cloud/griddb-mqtt-pipeline.git
cd Blogs
git checkout mqtt-griddb-pipeline
```

Start the Docker Compose stack:


```powershell
docker compose up --build
```

The application continues running and generates sensor readings every three seconds. Every 30 seconds, it queries GridDB and prints an analytics summary for each device.

Terminal output showing the subscriber connecting, readings being written to GridDB as they arrive over MQTT, and the periodic analytics summary.

![Terminal output showing MQTT messages being written to GridDB and analytics summaries](../images/mqtt-pipeline-terminal.png)


When you are finished, stop the containers with:

```powershell
docker compose down
```

## Monitoring the pipeline

Even a simple MQTT pipeline benefits from basic operational metrics. Useful indicators include:

- Messages received per second
- Messages written to GridDB
- Failed writes
- Subscriber reconnect count
- MQTT broker uptime
- Average ingestion latency



These metrics are not implemented in the demo. The application is focused on the MQTT-to-GridDB data flow. In a production deployment, these metrics could be added alongside centralized logging and monitoring.

## Further reading

- [GridDB Java API - Getting Started](https://docs.griddb.net/gettingstarted/java.html)
- [GridDB TQL Reference](https://docs.griddb.net/tqlreference/)
- [GridDB Features Reference](https://griddb.org/docs-en/manuals/GridDB_FeaturesReference.html) 
- [Eclipse Paho Java Client](https://eclipse.dev/paho/clients/java/)



## Conclusion


In this tutorial, we connected simulated IoT devices to GridDB through an MQTT broker. The publishers send sensor readings to Mosquitto, the Java subscriber receives those messages and stores them in GridDB TimeSeries containers, and the analytics component queries the stored data to produce summary statistics.
