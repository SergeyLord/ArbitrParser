package dev.sergeylord.ui;

import dev.sergeylord.history.DailyParsedStore;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.ArrayList;

/** Окно: дела, уже запарсенные сегодня. Клик по номеру — убрать из истории. */
public final class DailyParsedDialog {

    private DailyParsedDialog() {
    }

    public static void show(
            Window owner,
            DailyParsedStore store,
            String inn,
            Runnable onChanged
    ) {
        Stage dialog = new Stage();
        dialog.initOwner(owner);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle("Запарсено сегодня");
        dialog.setMinWidth(420);
        dialog.setMinHeight(360);

        String innKey = inn == null ? "" : inn.trim();
        ObservableList<String> rows = FXCollections.observableArrayList(
                new ArrayList<>(store.keysForToday(innKey))
        );

        Label note = new Label(
                "ИНН " + (innKey.isBlank() ? "—" : innKey)
                        + ". Клик по номеру — убрать из сегодняшней истории "
                        + "(дело снова попадёт в следующий прогон)."
        );
        note.getStyleClass().add("status-muted");
        note.setWrapText(true);

        ListView<String> list = new ListView<>(rows);
        list.setPlaceholder(new Label("Пока пусто"));
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setGraphic(null);
                    setOnMouseClicked(null);
                    return;
                }
                setText(item);
                setTooltip(new Tooltip("Убрать «" + item + "» из истории"));
                setOnMouseClicked(ev -> {
                    if (ev.getClickCount() >= 1 && item != null) {
                        if (store.removeToday(innKey, item)) {
                            rows.remove(item);
                            if (onChanged != null) {
                                onChanged.run();
                            }
                        }
                    }
                });
            }
        });
        VBox.setVgrow(list, Priority.ALWAYS);

        Button clearBtn = new Button("Почистить все");
        clearBtn.getStyleClass().add("button-secondary");
        clearBtn.setOnAction(e -> {
            store.clearToday(innKey);
            rows.clear();
            if (onChanged != null) {
                onChanged.run();
            }
        });

        Button closeBtn = new Button("Закрыть");
        closeBtn.getStyleClass().add("button-primary");
        closeBtn.setOnAction(e -> dialog.close());

        HBox bottom = new HBox(10, clearBtn, closeBtn);
        bottom.setAlignment(Pos.CENTER_RIGHT);

        VBox root = new VBox(12, note, list, bottom);
        root.setPadding(new Insets(14));
        root.getStyleClass().add("root");

        Scene scene = new Scene(root, 480, 440);
        var css = DailyParsedDialog.class.getResource("/dev/sergeylord/ui/app.css");
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
        dialog.setScene(scene);
        dialog.showAndWait();
    }
}
