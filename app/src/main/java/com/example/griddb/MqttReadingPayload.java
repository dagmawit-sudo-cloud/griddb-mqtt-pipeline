/*
 * GridDB + Java IoT Pipeline
 * Project: MQTT Demo
 * Author: -------
 * Date: 2026-07-18
 * Description:
 * MQTT-to-GridDB pipeline with Eclipse Mosquitto and Java.
  */
package com.example.griddb;

/**
 * Plain DTO for deserializing incoming MQTT payloads with Jackson. Kept
 * separate from SensorReading, which is shaped for GridDB's row mapping
 * (the @RowKey annotation) rather than JSON.
 */
public class MqttReadingPayload {
    public String deviceId;
    public double temperature;
    public double humidity;
}
