package com.pusula.desktop.controller;

import com.pusula.desktop.api.AuthApi;
import com.pusula.desktop.api.NotificationApi;
import com.pusula.desktop.dto.AuthRequest;
import com.pusula.desktop.dto.AccessContext;
import com.pusula.desktop.dto.AuthResponse;
import com.pusula.desktop.network.RetrofitClient;
import com.pusula.desktop.util.AlertHelper;
import com.pusula.desktop.util.UTF8Control;
import com.pusula.desktop.util.KeyboardShortcutHelper;
import com.pusula.desktop.util.NotificationService;
import com.pusula.desktop.util.PreferencesHelper;
import com.pusula.desktop.util.SessionManager;
import com.pusula.desktop.util.TableUiHelper;
import com.pusula.desktop.util.ThemeHelper;
import com.pusula.desktop.util.ViewTransitionHelper;
import javafx.animation.PauseTransition;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.materialdesign2.MaterialDesignA;
import org.kordamp.ikonli.materialdesign2.MaterialDesignB;
import org.kordamp.ikonli.materialdesign2.MaterialDesignC;
import org.kordamp.ikonli.materialdesign2.MaterialDesignF;
import org.kordamp.ikonli.materialdesign2.MaterialDesignH;
import org.kordamp.ikonli.materialdesign2.MaterialDesignI;
import org.kordamp.ikonli.materialdesign2.MaterialDesignL;
import org.kordamp.ikonli.materialdesign2.MaterialDesignM;
import org.kordamp.ikonli.materialdesign2.MaterialDesignP;
import org.kordamp.ikonli.materialdesign2.MaterialDesignV;
import org.kordamp.ikonli.materialdesign2.MaterialDesignW;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import java.io.IOException;
import java.util.Locale;
import java.util.Map;

public class MainDashboardController {
    private static final String SIDEBAR_COLLAPSED_PREFERENCE = "shell.sidebarCollapsed";

    @FXML private BorderPane appShell;
    @FXML private VBox sidebar;
    @FXML private VBox operationsNavGroup;
    @FXML private VBox salesNavGroup;
    @FXML private VBox assetsNavGroup;
    @FXML private VBox managementNavGroup;
    @FXML private Label operationsNavLabel;
    @FXML private Label salesNavLabel;
    @FXML private Label assetsNavLabel;
    @FXML private ImageView brandMark;
    @FXML private Label managementNavLabel;
    @FXML private VBox sidebarBrandCopy;
    @FXML private Button btnSidebarToggle;
    @FXML private Button logoutButton;
    @FXML
    private StackPane contentArea;
    @FXML private HBox topbarIdentity;
    @FXML private VBox topbarUserCopy;
    @FXML private Label topbarUserAvatar;
    @FXML private Label topbarUserName;
    @FXML private Label topbarUserRole;
    @FXML private Label topbarPlanLabel;
    @FXML
    private Label pageTitleLabel;
    @FXML
    private Label pageSubtitleLabel;
    @FXML
    private Button btnThemeToggle;
    @FXML private Button btnNotifications;
    @FXML private Label notificationBadge;
    @FXML
    private Button navDashboard;
    @FXML
    private Button navTickets;
    @FXML private Button navMaintenance;
    @FXML private void showMaintenance(){if(SessionManager.isAdmin())MaintenanceDialog.office(navMaintenance.getScene().getWindow());}
    @FXML
    private Button navServicePhotos;
    @FXML private Button navServiceNetwork;
    @FXML private Button navSupport;
    @FXML
    private Button navInventory;
    @FXML
    private Button navCustomers;
    @FXML
    private Button btnFinance;
    @FXML
    private Button btnSettings;
    @FXML
    private Button btnActivityLog;
    @FXML
    private Button btnCommercial;
    @FXML
    private Button btnProposals;

    private boolean isDark = false;
    private Button activeNavButton;
    @FXML private Button trialButton;
    private AccessContext access;
    private boolean loadingAccess;
    private final PauseTransition accessTimer = new PauseTransition();
    private long accessRevision;

    private void loadAccess(boolean start) {
        if (loadingAccess || accessRevision != SessionManager.getSupportRevision() || !SessionManager.isLoggedIn()) return;
        accessTimer.stop();
        loadingAccess = true;
        trialButton.setDisable(true);
        if (start) trialButton.setText("Başlatılıyor…");
        String bearer = "Bearer " + SessionManager.getToken();
        AuthApi api = RetrofitClient.getClient().create(AuthApi.class);
        (start ? api.startTrial(bearer) : api.access(bearer)).enqueue(new Callback<AccessContext>() {
            @Override public void onResponse(Call<AccessContext> call, Response<AccessContext> response) {
                Platform.runLater(() -> finishAccess(response.body(), start));
            }
            @Override public void onFailure(Call<AccessContext> call, Throwable error) {
                Platform.runLater(() -> finishAccess(null, start));
            }
        });
    }

    private void finishAccess(AccessContext result, boolean start) {
        if (accessRevision != SessionManager.getSupportRevision()) return;
        loadingAccess = false;
        trialButton.setDisable(false);
        boolean admin = "COMPANY_ADMIN".equals(SessionManager.getUserRole());
        double delay = 900;
        if (SessionManager.applyAccess(accessRevision, result)) {
            access = result;
            setupUserProfile();
            applyPlanFeatures();
            refreshNavigationGroups();
            trialButton.setText(result.buttonText());
            setVisibleAndManaged(trialButton, admin && (result.eligible() || result.active()));
            boolean warn = result.active() && result.trialDaysRemaining() <= 3;
            trialButton.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("ending"), warn);
            if (result.active()) {
                try {
                    java.time.Instant end = java.time.Instant.parse(result.patronTrial().endsAt());
                    long left = java.time.Duration.between(java.time.Instant.now(), end).getSeconds();
                    if (left > 0) delay = Math.min(delay, left + 1);
                    trialButton.setTooltip(new Tooltip("Bitiş: " + end.atZone(java.time.ZoneId.of("Europe/Istanbul"))
                            .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")) + " · Türkiye saati"));
                } catch (java.time.DateTimeException | NullPointerException ignored) { /* Use server day count. */ }
            } else trialButton.setTooltip(null);
        } else {
            access = null;
            delay = 120;
            trialButton.setText("Paketi yenile");
            setVisibleAndManaged(trialButton, admin);
            if (start) NotificationService.modal(currentStage(), NotificationService.Kind.WARNING,
                    "Deneme doğrulanamadı", "Paketinizi yenileyerek durumu kontrol edin.");
        }
        accessTimer.setDuration(Duration.seconds(delay));
        accessTimer.setOnFinished(event -> loadAccess(false));
        accessTimer.playFromStart();
    }

    @FXML private void showTrial() {
        if (loadingAccess || !"COMPANY_ADMIN".equals(SessionManager.getUserRole())) return;
        if (access == null) { loadAccess(false); return; }
        if (access.active()) {
            NotificationService.modal(currentStage(), NotificationService.Kind.INFO, "Patron denemesi",
                    access.trialDaysRemaining() + " gün kaldı. Abone olmazsanız Çırak paketine dönersiniz. "
                    + "Ücret alınmaz, kayıtlarınız korunur.");
            return;
        }
        if (!access.eligible()) return;
        boolean confirmed = NotificationService.confirm(currentStage(), "Patron’u 7 gün ücretsiz denemek ister misiniz?",
                "İşletmenizin tek deneme hakkı şimdi başlar. Kart gerekmez. Abone olmazsanız 7 gün sonra "
                + "ücret alınmadan Çırak paketine dönersiniz. Kayıtlarınız korunur.");
        if (confirmed && access != null && access.eligible()) loadAccess(true);
    }

    private Timeline notificationRefreshTimer;
    private Timeline supportRefreshTimer;
    private Runnable refreshSupport=()->{};
    private boolean sidebarCollapsed;

    // Load saved theme preference
    {
        isDark = PreferencesHelper.isDarkMode();
        ThemeHelper.applyGlobalTheme(isDark);
    }

    // Screensaver fields
    private static final int IDLE_TIMEOUT_SECONDS = Math.max(
            60,
            Integer.getInteger("pusula.idleTimeoutSeconds", 10 * 60));
    private PauseTransition idleTimer;
    private Parent screensaverView;
    private ScreensaverController screensaverController;

    @FXML
    public void initialize() {
        SessionManager.setSessionExpiredHandler(this::handleSessionExpired);
        setupUserProfile();
        setupNavigationIcons();
        setupSupportBadge();
        setupThemeToggleIcon();
        setupSidebar();
        if (SessionManager.isAdmin()) {
            btnNotifications.setGraphic(FontIcon.of(MaterialDesignB.BELL_OUTLINE, 20));
            btnNotifications.setTooltip(new Tooltip("Bildirimler"));
            refreshNotificationBadge();
            notificationRefreshTimer = new Timeline(new KeyFrame(Duration.seconds(60), event -> refreshNotificationBadge()));
            notificationRefreshTimer.setCycleCount(Timeline.INDEFINITE);
            notificationRefreshTimer.play();
        } else {
            hideButton(btnNotifications);
            notificationBadge.setVisible(false);
            notificationBadge.setManaged(false);
        }

        // Hide Finance, Settings and Activity Log for Technicians
        if (SessionManager.isTechnician()) {
            hideButton(btnFinance);
            hideButton(btnSettings);
            hideButton(btnActivityLog);
            hideButton(navServicePhotos);
            hideButton(navServiceNetwork);
        }

        applyPlanFeatures();
        refreshNavigationGroups();

        contentArea.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                ThemeHelper.applyToScene(newScene, isDark);
                newScene.widthProperty().addListener((observable, oldWidth, newWidth) -> {
                    applyTopbarState(newWidth.doubleValue());
                });
                applyTopbarState(newScene.getWidth());
            }
        });

        setupIdleTimer();
        accessRevision = SessionManager.getSupportRevision();
        loadAccess(false);
        showDashboard();
        Platform.runLater(this::registerKeyboardShortcuts);
    }

    private void hideButton(Button button) {
        if (button != null) {
            button.setVisible(false);
            button.setManaged(false);
        }
    }

    private void applyPlanFeatures() {
        setVisibleAndManaged(navMaintenance, SessionManager.isAdmin() && SessionManager.hasFeature("SERVICE_TICKETS"));
        hideUnlessEnabled(navInventory, "BASIC_INVENTORY");
        hideUnlessEnabled(navCustomers, "CUSTOMER_MANAGEMENT");
        hideUnlessEnabled(btnFinance, "FINANCE_MODULE");
        hideUnlessEnabled(btnActivityLog, "AUDIT_LOGS");
        hideUnlessEnabled(btnCommercial, "COMMERCIAL_DEVICES");
        hideUnlessEnabled(btnProposals, "PROPOSAL_MODULE");
    }

    private void hideUnlessEnabled(Button button, String featureKey) {
        boolean adminOnly = button == btnFinance || button == btnActivityLog;
        setVisibleAndManaged(button, (!adminOnly || SessionManager.isAdmin()) && SessionManager.hasFeature(featureKey));
    }

    private void setupUserProfile() {
        String username = SessionManager.getUsername();
        if (username != null && !username.isBlank()) {
            topbarUserName.setText(username);
            String[] names = username.strip().split("\\s+");
            String initials = names[0].substring(0, 1);
            if (names.length > 1) initials += names[names.length - 1].substring(0, 1);
            topbarUserAvatar.setText(initials.toUpperCase(Locale.forLanguageTag("tr")));
        }
        String role = SessionManager.getUserRole();
        if (role != null) {
            topbarUserRole.setText(TableUiHelper.roleLabel(role));
        }
        String plan = SessionManager.getPlanType();
        topbarPlanLabel.setText(plan == null || plan.isBlank()
                ? "PUSULA"
                : plan.replace('_', ' ').toUpperCase(Locale.ROOT));
    }

    private void applyTopbarState(double width) {
        boolean showIdentityCopy = width <= 0 || width >= 900;
        boolean showPlan = width <= 0 || width >= 1080;
        setVisibleAndManaged(topbarUserCopy, showIdentityCopy);
        setVisibleAndManaged(topbarPlanLabel, showPlan);
        if (topbarIdentity != null) {
            topbarIdentity.setAccessibleText(topbarUserName.getText() + ", " + topbarUserRole.getText());
        }
    }

    private void setupNavigationIcons() {
        setNavIcon(navDashboard, MaterialDesignV.VIEW_DASHBOARD_OUTLINE);
        setNavIcon(navTickets, MaterialDesignC.CLIPBOARD_TEXT_OUTLINE);
        setNavIcon(navMaintenance, MaterialDesignC.CALENDAR_MONTH_OUTLINE);
        setNavIcon(navServicePhotos, MaterialDesignI.IMAGE_MULTIPLE_OUTLINE);
        setNavIcon(navServiceNetwork, MaterialDesignA.ACCOUNT_NETWORK_OUTLINE);
        setNavIcon(navSupport, MaterialDesignC.COMMENT_QUESTION_OUTLINE);
        setNavIcon(navInventory, MaterialDesignP.PACKAGE_VARIANT);
        setNavIcon(navCustomers, MaterialDesignA.ACCOUNT_MULTIPLE_OUTLINE);
        setNavIcon(btnCommercial, MaterialDesignC.CART_OUTLINE);
        setNavIcon(btnProposals, MaterialDesignF.FILE_DOCUMENT_OUTLINE);
        setNavIcon(btnFinance, MaterialDesignW.WALLET_OUTLINE);
        setNavIcon(btnSettings, MaterialDesignC.COG_OUTLINE);
        setNavIcon(btnActivityLog, MaterialDesignH.HISTORY);
        setNavIcon(logoutButton, MaterialDesignL.LOGOUT);
    }

    private void setupSupportBadge() {
        var capturedToken=SessionManager.getToken();var capturedRevision=SessionManager.getSupportRevision();
        var api=RetrofitClient.getClient().newBuilder().client(new okhttp3.OkHttpClient()).build().create(com.pusula.desktop.support.SupportApi.class);
        api.contact().enqueue(new retrofit2.Callback<>() {
            public void onResponse(retrofit2.Call<com.pusula.desktop.support.SupportModels.Contact> call,retrofit2.Response<com.pusula.desktop.support.SupportModels.Contact> response) {
                if(!response.isSuccessful()||response.body()==null||!response.body().enabled())return;
                javafx.application.Platform.runLater(()->{if(capturedRevision!=SessionManager.getSupportRevision())return;
                    refreshSupport=()->{if(navSupport.getScene()==null||navSupport.getScene().getWindow()==null||!navSupport.getScene().getWindow().isFocused())return;
                        api.unread("Bearer "+capturedToken).enqueue(new retrofit2.Callback<>(){
                            public void onResponse(retrofit2.Call<java.util.Map<String,Long>> c,retrofit2.Response<java.util.Map<String,Long>> r){if(r.isSuccessful()&&r.body()!=null)javafx.application.Platform.runLater(()->{if(capturedRevision==SessionManager.getSupportRevision()){long count=r.body().getOrDefault("count",0L);if(SessionManager.isTechnician()){
                                btnNotifications.setGraphic(FontIcon.of(MaterialDesignB.BELL_OUTLINE,20));
                                btnNotifications.setVisible(true);btnNotifications.setManaged(true);
                                notificationBadge.setVisible(count>0);notificationBadge.setManaged(count>0);notificationBadge.setText(String.valueOf(count));
                            }
                            navSupport.setText("Yardım ve Destek"+(count>0?" ("+count+")":""));}});}
                            public void onFailure(retrofit2.Call<java.util.Map<String,Long>> c,Throwable error){}
                        });};
                    refreshSupport.run();supportRefreshTimer=new Timeline(new KeyFrame(Duration.seconds(30),e->refreshSupport.run()));supportRefreshTimer.setCycleCount(Timeline.INDEFINITE);supportRefreshTimer.play();
                });
            }
            public void onFailure(retrofit2.Call<com.pusula.desktop.support.SupportModels.Contact> call,Throwable error){}
        });
    }

    private void setupSidebar() {
        btnSidebarToggle.setTooltip(new Tooltip("Menüyü daralt veya genişlet"));
        btnSidebarToggle.setAccessibleText("Yan menüyü daralt veya genişlet");
        sidebarCollapsed = PreferencesHelper.getBoolean(SIDEBAR_COLLAPSED_PREFERENCE, false);
        applySidebarState(false);
    }

    @FXML
    private void toggleSidebar() {
        sidebarCollapsed = !sidebarCollapsed;
        PreferencesHelper.setBoolean(SIDEBAR_COLLAPSED_PREFERENCE, sidebarCollapsed);
        applySidebarState(true);
    }

    private void applySidebarState(boolean animate) {
        if (sidebarCollapsed) {
            if (!appShell.getStyleClass().contains("sidebar-collapsed")) {
                appShell.getStyleClass().add("sidebar-collapsed");
            }
        } else {
            appShell.getStyleClass().remove("sidebar-collapsed");
        }

        setVisibleAndManaged(brandMark, !sidebarCollapsed);
        setVisibleAndManaged(sidebarBrandCopy, !sidebarCollapsed);
        btnSidebarToggle.setGraphic(FontIcon.of(sidebarCollapsed
                ? MaterialDesignM.MENU_OPEN : MaterialDesignV.VIEW_SPLIT_VERTICAL, 20));
        for (Label label : navigationSectionLabels()) {
            setVisibleAndManaged(label, !sidebarCollapsed);
        }

        for (Button button : navigationButtons()) {
            if (button == null) continue;
            if (button.getAccessibleText() == null || button.getAccessibleText().isBlank()) {
                button.setAccessibleText(button.getText());
            }
            if (button.getTooltip() == null || !button.getText().equals(button.getTooltip().getText())) {
                button.setTooltip(new Tooltip(button.getText()));
            }
            button.setContentDisplay(sidebarCollapsed ? ContentDisplay.GRAPHIC_ONLY : ContentDisplay.LEFT);
            button.setMinWidth(0);
            button.setMaxWidth(Double.MAX_VALUE);
        }

        if (animate) {
            javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(
                    javafx.util.Duration.millis(140), sidebar);
            fade.setFromValue(0.78);
            fade.setToValue(1);
            fade.play();
        }
    }

    private java.util.List<Button> navigationButtons() {
        return java.util.List.of(navDashboard, navTickets, navMaintenance, navServicePhotos, navServiceNetwork,
                navCustomers, btnProposals, btnCommercial, navInventory, btnFinance,
                btnSettings, btnActivityLog, navSupport, logoutButton);
    }

    private java.util.List<Label> navigationSectionLabels() {
        return java.util.List.of(operationsNavLabel, salesNavLabel, assetsNavLabel,
                managementNavLabel);
    }

    private void refreshNavigationGroups() {
        refreshNavigationGroup(operationsNavGroup);
        refreshNavigationGroup(salesNavGroup);
        refreshNavigationGroup(assetsNavGroup);
        refreshNavigationGroup(managementNavGroup);
    }

    private void refreshNavigationGroup(VBox group) {
        if (group == null) return;
        boolean hasVisibleAction = group.getChildren().stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .anyMatch(Button::isVisible);
        group.setVisible(hasVisibleAction);
        group.setManaged(hasVisibleAction);
    }

    private void setVisibleAndManaged(javafx.scene.Node node, boolean visible) {
        if (node == null) return;
        node.setVisible(visible);
        node.setManaged(visible);
    }

    private void setNavIcon(Button button, org.kordamp.ikonli.Ikon icon) {
        if (button == null) {
            return;
        }
        FontIcon fontIcon = FontIcon.of(icon, 20);
        button.setGraphic(fontIcon);
    }

    private void setupThemeToggleIcon() {
        updateThemeToggleIcon();
    }

    private void updateThemeToggleIcon() {
        org.kordamp.ikonli.Ikon iconCode = isDark ? MaterialDesignW.WEATHER_SUNNY : MaterialDesignW.WEATHER_NIGHT;
        FontIcon icon = FontIcon.of(iconCode, 20);
        btnThemeToggle.setGraphic(icon);
        btnThemeToggle.setAccessibleText(isDark ? "Açık temaya geç" : "Koyu temaya geç");
        btnThemeToggle.setTooltip(new Tooltip(btnThemeToggle.getAccessibleText()));
    }

    private void setActiveNav(Button button) {
        if (activeNavButton != null) {
            activeNavButton.getStyleClass().remove("active");
        }
        activeNavButton = button;
        if (activeNavButton != null && !activeNavButton.getStyleClass().contains("active")) {
            activeNavButton.getStyleClass().add("active");
        }
    }

    private void loadContent(Parent view, String title, String subtitle, Button navButton) {
        if (screensaverView != null && contentArea.getChildren().contains(screensaverView)) {
            hideScreensaver();
        }
        setActiveNav(navButton != null ? navButton : btnNotifications);
        pageTitleLabel.setText(title);
        pageSubtitleLabel.setText(subtitle != null ? subtitle : "");
        setVisibleAndManaged(pageSubtitleLabel, subtitle != null && !subtitle.isBlank());
        ViewTransitionHelper.swapContent(contentArea,
                com.pusula.desktop.util.ResponsiveLayoutSupport.wrapPage(view));
    }

    private java.util.ResourceBundle bundle() {
        return java.util.ResourceBundle.getBundle("i18n.messages",
                new java.util.Locale("tr", "TR"), new UTF8Control());
    }

    /**
     * Registers global keyboard shortcuts for navigation.
     * Ctrl+D: Dashboard, Ctrl+S: Service, Ctrl+I: Inventory, etc.
     */
    private void registerKeyboardShortcuts() {
        Scene scene = contentArea.getScene();
        if (scene == null)
            return;

        KeyboardShortcutHelper.registerGlobalShortcuts(scene, new KeyboardShortcutHelper.ShortcutHandler() {
            @Override
            public void onDashboard() {
                showDashboard();
            }

            @Override
            public void onServiceManagement() {
                showServiceManagement();
            }

            @Override
            public void onInventory() {
                showInventory();
            }

            @Override
            public void onFinance() {
                if (!SessionManager.isTechnician()) {
                    showFinance();
                }
            }

            @Override
            public void onCustomers() {
                showCustomers();
            }

            @Override
            public void onLogout() {
                handleLogout();
            }

            @Override
            public void onRefresh() {
                showDashboard(); // Reload current view
            }

            @Override
            public void onToggleFullscreen() {
                javafx.stage.Stage stage = (javafx.stage.Stage) contentArea.getScene().getWindow();
                stage.setFullScreen(!stage.isFullScreen());
            }

            @Override
            public void onToggleTheme() {
                toggleTheme();
            }
        });
    }

    @FXML
    private void toggleTheme() {
        Scene scene = contentArea.getScene();
        if (scene == null) return;
        isDark = !isDark;
        ThemeHelper.applyToScene(scene, isDark);
        PreferencesHelper.setDarkMode(isDark);
        updateThemeToggleIcon();
    }

    @FXML
    public void showDashboard() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/dashboard.fxml"), bundle());
            Parent view = loader.load();
            DashboardController controller = loader.getController();
            controller.setMainController(this);
            loadContent(view, bundle().getString("menu.dashboard"), null, navDashboard);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    public void showServiceManagement() {
        openServiceList(ServiceTicketController.TicketFilter.PENDING_ASSIGNMENT);
    }

    void openServiceList(ServiceTicketController.TicketFilter filter) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/service_tickets.fxml"), bundle());
            Parent view = loader.load();
            ServiceTicketController controller = loader.getController();
            controller.selectFilter(filter);
            loadContent(view, bundle().getString("tickets.title"), "", navTickets);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    public void showNotifications() {
        if (SessionManager.isTechnician()) {
            var revision=SessionManager.getSupportRevision();
            var api=RetrofitClient.getClient().create(com.pusula.desktop.support.SupportApi.class);
            api.alerts("Bearer "+SessionManager.getToken()).enqueue(new Callback<>() {
                public void onResponse(Call<java.util.List<com.pusula.desktop.support.SupportModels.Alert>> c,Response<java.util.List<com.pusula.desktop.support.SupportModels.Alert>> r){
                    Platform.runLater(()->{
                        if(revision!=SessionManager.getSupportRevision())return;
                        if(!r.isSuccessful()||r.body()==null||r.body().isEmpty()){showSupport();return;}
                        var menu=new javafx.scene.control.ContextMenu();
                        r.body().stream().map(com.pusula.desktop.support.SupportModels.Alert::ticketId).distinct().forEach(id->{
                            var item=new javafx.scene.control.MenuItem("Destek yanıtı · DST-"+String.format("%06d",id));
                            item.setOnAction(e->{if(revision==SessionManager.getSupportRevision())openSupportFromNotification(id);});
                            menu.getItems().add(item);
                        });
                        menu.show(btnNotifications,javafx.geometry.Side.BOTTOM,0,0);
                    });
                }
                public void onFailure(Call<java.util.List<com.pusula.desktop.support.SupportModels.Alert>> c,Throwable e){
                    Platform.runLater(()->{if(revision==SessionManager.getSupportRevision())showSupport();});
                }
            });
            return;
        }
        if (!SessionManager.isAdmin()) return;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/notifications.fxml"), bundle());
            Parent view = loader.load();
            NotificationsController controller = loader.getController();
            controller.setMainController(this);
            loadContent(view, "Bildirimler", "Önemli operasyon hareketleri", null);
            refreshNotificationBadge();
        } catch (Exception e) {
            AlertHelper.showAlert(Alert.AlertType.ERROR, contentArea.getScene().getWindow(), "Hata", "Bildirimler açılamadı.");
        }
    }

    public void openTicketFromNotification(Long ticketId) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/service_tickets.fxml"), bundle());
            Parent view = loader.load();
            ServiceTicketController controller = loader.getController();
            controller.openTicketWhenReady(ticketId);
            loadContent(view, bundle().getString("tickets.title"), "Servis fişi #" + ticketId, navTickets);
        } catch (Exception e) {
            showServiceManagement();
        }
    }

    public void refreshNotificationBadge() {
        if (!SessionManager.isAdmin() || notificationBadge == null) return;
        NotificationApi api = RetrofitClient.getClient().create(NotificationApi.class);
        api.unreadCount().enqueue(new Callback<>() {
            @Override public void onResponse(Call<Map<String, Long>> call, Response<Map<String, Long>> response) {
                long count = response.isSuccessful() && response.body() != null
                        ? response.body().getOrDefault("count", 0L) : 0L;
                Platform.runLater(() -> {
                    notificationBadge.setText(count > 99 ? "99+" : Long.toString(count));
                    notificationBadge.setVisible(count > 0); notificationBadge.setManaged(count > 0);
                });
            }
            @Override public void onFailure(Call<Map<String, Long>> call, Throwable throwable) { }
        });
    }

    @FXML
    public void showServicePhotos() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/service_photos.fxml"), bundle());
            Parent view = loader.load();
            loadContent(view, "Servis Görselleri", "Müşteri ve iş emrine göre servis görselleri", navServicePhotos);
        } catch (Exception e) {
            AlertHelper.showAlert(Alert.AlertType.ERROR, contentArea.getScene().getWindow(),
                    "Hata", "Servis görselleri yüklenemedi: " + e.getMessage());
        }
    }

    @FXML
    public void showServiceNetwork() {
        showServiceNetwork(null,null);
    }
    public void showServiceNetwork(String reference,Long id) {
        if (!SessionManager.isAdmin()) return;
        loadContent(new ServiceNetworkView(this,reference,id), "Servis Ağı", "Alt servisler, iş gönderimi ve operasyon takibi", navServiceNetwork);
    }

    @FXML
    public void showInventory() {
        showInventory(false);
    }

    public void showInventory(boolean filterCritical) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/inventory.fxml"), bundle());
            Parent view = loader.load();
            if (filterCritical) {
                InventoryController controller = loader.getController();
                controller.filterCriticalStocks();
            }
            loadContent(view, bundle().getString("menu.inventory"), null, navInventory);
        } catch (Exception e) {
            e.printStackTrace();
            AlertHelper.showAlert(Alert.AlertType.ERROR, contentArea.getScene().getWindow(),
                    "Hata", "Envanter yüklenemedi: " + e.getMessage());
        }
    }

    @FXML
    public void showCustomers() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/customers.fxml"), bundle());
            Parent view = loader.load();
            loadContent(view, bundle().getString("menu.customers"), null, navCustomers);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @FXML
    public void showCommercialDevices() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/commercial_device_view.fxml"), bundle());
            Parent view = loader.load();
            loadContent(view, bundle().getString("menu.commercial"), null, btnCommercial);
        } catch (Exception e) {
            e.printStackTrace();
            AlertHelper.showAlert(Alert.AlertType.ERROR, contentArea.getScene().getWindow(),
                    "Hata", "Cihaz satış yüklenemedi: " + e.getMessage());
        }
    }

    @FXML
    public void showFinance() {
        // Double authentication for Finance
        if (SessionManager.isAdmin()) {
            showPasswordVerificationDialog(() -> navigateToFinance());
        }
    }

    @FXML
    public void showProposals() {
        openProposals(false);
    }

    void openProposals(boolean draftsOnly) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/proposal_view.fxml"), bundle());
            Parent content = loader.load();
            if (draftsOnly) loader.<ProposalViewController>getController().selectDrafts();
            loadContent(content, "Teklifler", null, btnProposals);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @FXML
    private void showSettings() {
        // Double authentication for Settings
        if (SessionManager.isAdmin()) {
            showPasswordVerificationDialog(() -> navigateToSettings());
        }
    }

    @FXML private void showSupport() {
        openSupportFromNotification(null);
    }
    void openSupportFromNotification(Long ticketId) {
        loadContent(new SupportCenterView(ticketId,()->{refreshSupport.run();refreshNotificationBadge();}), "Yardım ve Destek", "Sorular, hatalar ve geliştirme önerileri", navSupport);
    }

    @FXML
    private void showActivityLog() {
        // Double authentication for Activity Log (Admin only)
        if (SessionManager.isAdmin()) {
            showPasswordVerificationDialog(() -> navigateToActivityLog());
        } else {
            AlertHelper.showAlert(Alert.AlertType.WARNING, contentArea.getScene().getWindow(),
                    "Erişim Reddedildi", "Bu işlem için yönetici yetkisi gereklidir.");
        }
    }

    private void navigateToFinance() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/finance_view.fxml"), bundle());
            Parent view = loader.load();
            loadContent(view, bundle().getString("menu.finance"), null, btnFinance);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void navigateToSettings() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/settings_view.fxml"), bundle());
            Parent view = loader.load();
            loadContent(view, bundle().getString("menu.settings"), null, btnSettings);
        } catch (Exception e) {
            e.printStackTrace();
            AlertHelper.showAlert(Alert.AlertType.ERROR, contentArea.getScene().getWindow(),
                    "Hata", "Ayarlar yüklenemedi: " + e.getMessage());
        }
    }

    private void navigateToActivityLog() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/activity_log.fxml"), bundle());
            Parent view = loader.load();
            loadContent(view, bundle().getString("menu.activity_log"), null, btnActivityLog);
        } catch (Exception e) {
            e.printStackTrace();
            AlertHelper.showAlert(Alert.AlertType.ERROR, contentArea.getScene().getWindow(),
                    "Hata", "Aktivite geçmişi yüklenemedi: " + e.getMessage());
        }
    }

    private void showPasswordVerificationDialog(Runnable onSuccess) {
        NotificationService.promptSecret(contentArea.getScene().getWindow(),
                        "Şifre Doğrulama",
                        "Finansal veya yönetimsel alana erişmek için kendi yönetici şifrenizi girin.")
                .ifPresent(password -> verifyPassword(password, onSuccess));
    }

    private void verifyPassword(String password, Runnable onSuccess) {
        AuthRequest authRequest = new AuthRequest(SessionManager.getUsername(), password);
        AuthApi authApi = RetrofitClient.getClient().create(AuthApi.class);

        authApi.verifyPassword(authRequest).enqueue(new Callback<Map<String, Boolean>>() {
            @Override
            public void onResponse(Call<Map<String, Boolean>> call, Response<Map<String, Boolean>> response) {
                Platform.runLater(() -> {
                    if (response.isSuccessful() && response.body() != null &&
                            Boolean.TRUE.equals(response.body().get("valid"))) {
                        // Password is correct, execute success callback
                        onSuccess.run();
                    } else {
                        // Password is incorrect
                        AlertHelper.showAlert(Alert.AlertType.ERROR,
                                contentArea.getScene().getWindow(),
                                "Hata",
                                "Erişim Reddedildi: Şifre yanlış.");
                    }
                });
            }

            @Override
            public void onFailure(Call<Map<String, Boolean>> call, Throwable t) {
                Platform.runLater(() -> {
                    AlertHelper.showAlert(Alert.AlertType.ERROR,
                            contentArea.getScene().getWindow(),
                            "Hata",
                            "Doğrulama başarısız: " + t.getMessage());
                });
            }
        });
    }

    @FXML
    private void handleLogout() {
        stopSessionServices();
        SessionManager.clearSession();
        showLoginScene();
    }

    private void handleSessionExpired() {
        stopSessionServices();
        java.util.ResourceBundle messages = bundle();
        Stage stage = currentStage();
        closeSecondaryWindows(stage);
        NotificationService.modal(stage, NotificationService.Kind.WARNING,
                messages.getString("session.expired.title"),
                messages.getString("session.expired.message"));
        showLoginScene();
    }

    private void stopSessionServices() {
        accessRevision = -1;
        accessTimer.stop();
        if(supportRefreshTimer!=null){supportRefreshTimer.stop();supportRefreshTimer=null;}
        if (notificationRefreshTimer != null) {
            notificationRefreshTimer.stop();
            notificationRefreshTimer = null;
        }
        if (idleTimer != null) {
            idleTimer.stop();
        }
        hideScreensaver();
    }

    private void showLoginScene() {
        try {
            java.util.ResourceBundle bundle = java.util.ResourceBundle.getBundle("i18n.messages",
                    new java.util.Locale("tr", "TR"), new UTF8Control());
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/login.fxml"), bundle);
            Parent root = loader.load();
            Stage stage = currentStage();
            if (stage == null) {
                throw new IOException("Ana uygulama penceresi bulunamadı.");
            }
            Scene scene = new Scene(root, 960, 640);
            ThemeHelper.applyToScene(scene, ThemeHelper.isDarkMode());
            stage.setScene(scene);
            stage.setMaximized(false);
            stage.setTitle(bundle.getString("app.title"));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private Stage currentStage() {
        if (appShell != null && appShell.getScene() != null
                && appShell.getScene().getWindow() instanceof Stage stage) {
            return stage;
        }
        return javafx.stage.Window.getWindows().stream()
                .filter(javafx.stage.Window::isShowing)
                .filter(window -> window instanceof Stage stage && stage.getOwner() == null)
                .map(window -> (Stage) window)
                .findFirst()
                .orElse(null);
    }

    private void closeSecondaryWindows(Stage mainStage) {
        if (mainStage == null) return;
        java.util.List.copyOf(javafx.stage.Window.getWindows()).stream()
                .filter(window -> window != mainStage && window.isShowing())
                .forEach(javafx.stage.Window::hide);
    }

    // =================== SCREENSAVER METHODS ===================

    private void setupIdleTimer() {
        idleTimer = new PauseTransition(Duration.seconds(IDLE_TIMEOUT_SECONDS));
        idleTimer.setOnFinished(e -> {
            // Only show screensaver if no other windows are currently focused
            boolean hasActiveWindow = javafx.stage.Window.getWindows().stream()
                    .filter(w -> w instanceof Stage)
                    .anyMatch(w -> ((Stage) w).isFocused());

            if (!hasActiveWindow || isMainWindowFocused()) {
                showScreensaver();
            } else {
                // Another window is active, reset the timer
                resetIdleTimer();
            }
        });

        // Reset timer on any user activity in the main scene
        contentArea.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) {
                newScene.addEventFilter(MouseEvent.ANY, event -> resetIdleTimer());
                newScene.addEventFilter(KeyEvent.ANY, event -> {
                    resetIdleTimer();
                    // Hide screensaver on any key press
                    if (screensaverView != null && contentArea.getChildren().contains(screensaverView)) {
                        hideScreensaver();
                    }
                });
            }
        });

        // Track all window activity across the application
        javafx.stage.Window.getWindows()
                .addListener((javafx.collections.ListChangeListener<javafx.stage.Window>) change -> {
                    while (change.next()) {
                        if (change.wasAdded()) {
                            for (javafx.stage.Window window : change.getAddedSubList()) {
                                if (window instanceof Stage) {
                                    registerWindowActivityListeners((Stage) window);
                                }
                            }
                        }
                    }
                });

        idleTimer.play();
    }

    private boolean isMainWindowFocused() {
        Scene scene = contentArea.getScene();
        if (scene != null && scene.getWindow() instanceof Stage) {
            return ((Stage) scene.getWindow()).isFocused();
        }
        return false;
    }

    private void registerWindowActivityListeners(Stage stage) {
        // Reset idle timer when any child window gets activity
        stage.addEventFilter(MouseEvent.ANY, event -> resetIdleTimer());
        stage.addEventFilter(KeyEvent.ANY, event -> {
            resetIdleTimer();
            // Also hide screensaver if visible
            if (screensaverView != null && contentArea.getChildren().contains(screensaverView)) {
                Platform.runLater(this::hideScreensaver);
            }
        });
        // Also reset when window gains focus
        stage.focusedProperty().addListener((obs, wasFocused, isFocused) -> {
            if (isFocused) {
                resetIdleTimer();
            }
        });
    }

    private void resetIdleTimer() {
        if (idleTimer != null) {
            idleTimer.playFromStart();
        }
    }

    private void showScreensaver() {
        try {
            if (screensaverView == null) {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/view/screensaver_view.fxml"));
                screensaverView = loader.load();
                screensaverController = loader.getController();

                // Hide screensaver on click
                screensaverView.setOnMouseClicked(e -> hideScreensaver());
            }

            // Add screensaver overlay
            if (!contentArea.getChildren().contains(screensaverView)) {
                contentArea.getChildren().add(screensaverView);
                screensaverController.start();
            }
        } catch (IOException e) {
            System.err.println("Failed to load screensaver: " + e.getMessage());
        }
    }

    private void hideScreensaver() {
        if (screensaverView != null && contentArea.getChildren().contains(screensaverView)) {
            if (screensaverController != null) {
                screensaverController.stop();
            }
            contentArea.getChildren().remove(screensaverView);
        }
        resetIdleTimer();
    }
}
