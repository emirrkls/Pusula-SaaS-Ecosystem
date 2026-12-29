package com.pusula.desktop.util;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * Smooth page transitions for main content area.
 */
public final class ViewTransitionHelper {

    private ViewTransitionHelper() {
    }

    public static void swapContent(StackPane container, Node newContent) {
        if (container == null || newContent == null) {
            return;
        }

        container.getChildren().setAll(newContent);
        fadeIn(newContent);
    }

    private static void fadeIn(Node node) {
        Duration duration = Duration.millis(165);
        FadeTransition fade = new FadeTransition(duration, node);
        fade.setFromValue(0.74);
        fade.setToValue(1);
        TranslateTransition rise = new TranslateTransition(duration, node);
        rise.setFromY(5);
        rise.setToY(0);
        rise.setInterpolator(Interpolator.EASE_OUT);
        new ParallelTransition(fade, rise).play();
    }
}
