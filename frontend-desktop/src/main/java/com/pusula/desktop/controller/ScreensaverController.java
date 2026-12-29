package com.pusula.desktop.controller;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The idle view hides the workspace and shows only the local time and date. */
public class ScreensaverController {
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", Locale.forLanguageTag("tr-TR"));

    @FXML private Label timeLabel;
    @FXML private Label dateLabel;

    private final Timeline timer = new Timeline(new KeyFrame(Duration.seconds(1), event -> updateClock()));

    @FXML
    private void initialize() {
        timer.setCycleCount(Animation.INDEFINITE);
        updateClock();
    }

    public void start() {
        updateClock();
        timer.playFromStart();
    }

    public void stop() {
        timer.stop();
    }

    private void updateClock() {
        LocalDateTime now = LocalDateTime.now();
        timeLabel.setText(TIME.format(now));
        dateLabel.setText(DATE.format(now));
    }
}
