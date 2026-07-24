/*
 * GridDB + Java IoT Pipeline
 * Project: MQTT Demo
 * Author: -------
 * Date: 2026-07-18
 * Description:
 * MQTT-to-GridDB pipeline with Eclipse Mosquitto and Java.
  */
package com.example.griddb;

import com.toshiba.mwcloud.gs.Aggregation;
import com.toshiba.mwcloud.gs.AggregationResult;
import com.toshiba.mwcloud.gs.GSException;
import com.toshiba.mwcloud.gs.GridStore;
import com.toshiba.mwcloud.gs.TimeSeries;
import com.toshiba.mwcloud.gs.TimeUnit;
import com.toshiba.mwcloud.gs.TimestampUtils;

import java.util.Date;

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
        } else {
            System.out.println(deviceId + " | no readings yet in the last 5 minutes");
        }
    }
}
