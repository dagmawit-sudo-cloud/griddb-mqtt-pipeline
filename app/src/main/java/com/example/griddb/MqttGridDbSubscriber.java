/*
 * GridDB + Java IoT Pipeline
 * Project: MQTT Demo
 * Author: -------
 * Date: 2026-07-18
 * Description:
 * MQTT-to-GridDB pipeline with Eclipse Mosquitto and Java.
  */
package com.example.griddb;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.toshiba.mwcloud.gs.GridStore;
import com.toshiba.mwcloud.gs.TimeSeries;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

import java.util.Date;

/**
 * Subscribes to every device's reading topic and writes each message straight
 * into its corresponding GridDB TimeSeries container. This is the piece that
 * turns "messages arriving on a broker" into "durable, queryable time series
 * data" - everything upstream (the device, the broker) and downstream
 * (analytics) treats this as the boundary between the messaging world and the
 * storage world.
 */
public class MqttGridDbSubscriber {

    private final GridStore store;
    private final ObjectMapper mapper = new ObjectMapper();

    public MqttGridDbSubscriber(GridStore store) {
        this.store = store;
    }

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
                // No-op: this subscriber only consumes messages, it doesn't publish.
            }
        });

        client.connect(options);
        // Wildcard subscription: one topic filter covers every device's reading topic.
        client.subscribe("sensors/+/readings");
        System.out.println("Subscribed to sensors/+/readings on " + brokerUrl);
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

        System.out.printf("Wrote reading to GridDB | %s | temp=%.2f | humidity=%.2f%n",
                payload.deviceId, payload.temperature, payload.humidity);
    }
}
