/*
 * GridDB + Java IoT Pipeline
 * Project: MQTT Demo
 * Author: -------
 * Date: 2026-07-18
 * Description:
 * MQTT-to-GridDB pipeline with Eclipse Mosquitto and Java.
  */
package com.example.griddb;

import com.toshiba.mwcloud.gs.RowKey;

import java.util.Date;

public class SensorReading {
    @RowKey Date timestamp;
    String deviceId;
    double temperature;
    double humidity;
}
