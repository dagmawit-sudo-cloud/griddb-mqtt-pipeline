/*
 * GridDB + Java IoT Pipeline
 * Project: MQTT Demo
 * Author: -------
 * Date: 2026-07-18
 * Description:
 * MQTT-to-GridDB pipeline with Eclipse Mosquitto and Java.
  */
package com.example.griddb;

import com.toshiba.mwcloud.gs.GridStore;

public class Main {
    public static void main(String[] args) throws Exception {
        String brokerUrl = envOrDefault("MQTT_BROKER_URL", "tcp://localhost:1883");
        GridStore store = GridDbConnection.connect();

        // Start the GridDB-writing subscriber first, so it's ready before any
        // simulated devices start publishing.
        MqttGridDbSubscriber subscriber = new MqttGridDbSubscriber(store);
        subscriber.start(brokerUrl);

        // Simulate three IoT devices, each publishing on its own MQTT topic.
        String[] deviceIds = {"factory_floor_sensor_01", "factory_floor_sensor_02", "warehouse_sensor_01"};
        double[] baseTemps = {24.0, 20.0, 15.0};

        Thread[] publisherThreads = new Thread[deviceIds.length];
        for (int i = 0; i < deviceIds.length; i++) {
            Thread t = new Thread(new MqttDevicePublisher(brokerUrl, deviceIds[i], baseTemps[i]));
            t.setDaemon(true);
            t.setName("publisher-" + deviceIds[i]);
            t.start();
            publisherThreads[i] = t;
        }

        // Periodically print a rolling analytics summary, closing the loop from
        // "device -> broker -> subscriber -> GridDB" to "GridDB -> analytics".
        while (true) {
            Thread.sleep(30000);
            System.out.println("\n--- Analytics summary ---");
            for (String deviceId : deviceIds) {
                Analytics.printSummary(store, deviceId);
            }
        }
    }

    private static String envOrDefault(String key, String defaultValue) {
        String value = System.getenv(key);
        return (value == null || value.isEmpty()) ? defaultValue : value;
    }
}
