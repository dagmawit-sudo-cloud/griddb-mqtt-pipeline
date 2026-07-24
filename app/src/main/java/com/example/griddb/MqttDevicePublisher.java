/*
 * GridDB + Java IoT Pipeline
 * Project: MQTT Demo
 * Author: -------
 * Date: 2026-07-18
 * Description:
 * MQTT-to-GridDB pipeline with Eclipse Mosquitto and Java.
  */
package com.example.griddb;

import org.eclipse.paho.client.mqttv3.MqttClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.MqttMessage;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import java.nio.charset.StandardCharsets;
import java.util.Random;

/**
 * Stands in for a real IoT device. A real sensor would publish from an
 * embedded MQTT client on the device itself; this class publishes the same
 * kind of message from inside the demo so the full pipeline can be exercised
 * without physical hardware.
 */
public class MqttDevicePublisher implements Runnable {

    private final String brokerUrl;
    private final String deviceId;
    private final double baseTemp;

    public MqttDevicePublisher(String brokerUrl, String deviceId, double baseTemp) {
        this.brokerUrl = brokerUrl;
        this.deviceId = deviceId;
        this.baseTemp = baseTemp;
    }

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
