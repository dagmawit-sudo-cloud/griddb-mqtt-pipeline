/*
 * GridDB + Java IoT Pipeline
 * Project: MQTT Demo
 * Author: -------
 * Date: 2026-07-18
 * Description:
 * MQTT-to-GridDB pipeline with Eclipse Mosquitto and Java.
  */
package com.example.griddb;

import com.toshiba.mwcloud.gs.GSException;
import com.toshiba.mwcloud.gs.GridStore;
import com.toshiba.mwcloud.gs.Query;
import com.toshiba.mwcloud.gs.RowSet;
import com.toshiba.mwcloud.gs.TimeSeries;

import org.knowm.xchart.BitmapEncoder;
import org.knowm.xchart.XYChart;
import org.knowm.xchart.XYChartBuilder;
import org.knowm.xchart.style.Styler;

import java.awt.*;
import java.io.IOException;
import java.util.*;
import java.util.List;

public class ChartGenerator {

    public static void generateTemperatureChart(GridStore store, String[] deviceIds, String outputPath)
            throws GSException, IOException {
        System.out.println(" Generating temperature chart...");

        // Collect data for all devices (last 60 readings per device)
        Map<String, List<Double>> tempsMap = new HashMap<>();
        Map<String, List<Date>> timeMap = new HashMap<>();

        for (String deviceId : deviceIds) {
            TimeSeries<SensorReading> ts = store.putTimeSeries(deviceId, SensorReading.class);
            Query<SensorReading> query = ts.query("ORDER BY timestamp DESC LIMIT 60");
            RowSet<SensorReading> rows = query.fetch();

            List<Double> temps = new ArrayList<>();
            List<Date> times = new ArrayList<>();
            while (rows.hasNext()) {
                SensorReading r = rows.next();
                temps.add(r.temperature);
                times.add(r.timestamp);
            }
            // Reverse to chronological order (oldest first)
            Collections.reverse(temps);
            Collections.reverse(times);

            tempsMap.put(deviceId, temps);
            timeMap.put(deviceId, times);
        }

        // Create chart
        XYChart chart = new XYChartBuilder()
                .width(900).height(500)
                .title("MQTT Sensor Temperature Trends (Last 60 readings)")
                .xAxisTitle("Time").yAxisTitle("Temperature (°C)")
                .build();

        chart.getStyler().setLegendPosition(Styler.LegendPosition.InsideNE);
        chart.getStyler().setDatePattern("HH:mm:ss");
        chart.getStyler().setMarkerSize(4);
        chart.getStyler().setPlotGridLinesVisible(true);

        // Colors: GridDB teal, amber, red
        Color[] colors = {new Color(45, 212, 191), new Color(245, 166, 35), new Color(239, 68, 68)};

        // Add series for each device
        int colorIndex = 0;
        for (String deviceId : deviceIds) {
            List<Date> times = timeMap.get(deviceId);
            List<Double> temps = tempsMap.get(deviceId);
            if (temps != null && !temps.isEmpty()) {
                chart.addSeries(deviceId, times, temps)
                        .setLineColor(colors[colorIndex % colors.length]);
                colorIndex++;
            }
        }

        // Save to PNG
        BitmapEncoder.saveBitmap(chart, outputPath, BitmapEncoder.BitmapFormat.PNG);
        System.out.println(" Chart saved to: " + outputPath + ".png");
    }
}