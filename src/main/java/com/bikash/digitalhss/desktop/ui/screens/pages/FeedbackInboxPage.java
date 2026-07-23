package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Teacher/admin: read student feedback and reply. Mirrors the website
 * toolFeedback() — reply writes admin_reply/status/replied_by to student_feedback.
 */
public class FeedbackInboxPage implements Page {
    private final VBox list = new VBox(12);

    @Override public String title() { return "Feedback Inbox"; }
    @Override public String icon() { return "inbox"; }

    @Override
    public Node build() {
        list.getChildren().add(new ProgressIndicator());
        VBox root = new VBox(16, Ui.h2("Student feedback"), list);
        load();
        return root;
    }

    private void load() {
        Bg.run(() -> Supabase.from("student_feedback")
                        .select("id,student_name,student_email,message,status,admin_reply,created_at")
                        .order("created_at", false).list(),
                this::render,
                err -> list.getChildren().setAll(Ui.muted("Could not load feedback.")));
    }

    private void render(JsonArray arr) {
        list.getChildren().clear();
        if (arr.isEmpty()) { list.getChildren().add(Ui.muted("No feedback yet.")); return; }
        for (JsonElement e : arr) list.getChildren().add(card(e.getAsJsonObject()));
    }

    private Node card(JsonObject f) {
        String id = str(f, "id");
        Label who = new Label(orDefault(str(f, "student_name"), "Student"));
        who.setStyle("-fx-font-weight:700;");
        Label when = Ui.muted(when(str(f, "created_at")));
        HBox head = new HBox(10, who, Ui.grow(), when);
        head.setAlignment(Pos.CENTER_LEFT);

        Label email = Ui.muted(str(f, "student_email"));
        Label body = Ui.body(str(f, "message"));

        VBox card = new VBox(8, head, email, body);
        card.getStyleClass().add("list-item");

        if ("replied".equals(str(f, "status")) && !str(f, "admin_reply").isBlank()) {
            VBox replied = new VBox(2, Ui.styled(new Label("Reply sent"), "muted"),
                    Ui.body(str(f, "admin_reply")));
            replied.getStyleClass().add("reply-box");
            replied.setStyle("-fx-padding:10;");
            card.getChildren().add(replied);
        }

        TextArea reply = new TextArea(str(f, "admin_reply"));
        reply.setPromptText("Write a reply…");
        reply.setPrefRowCount(2);
        reply.setWrapText(true);
        Button send = Ui.primary("replied".equals(str(f, "status")) ? "Update reply" : "Send reply");
        Label status = new Label();
        send.setOnAction(ev -> sendReply(id, reply.getText().trim(), send, status));

        HBox actions = new HBox(10, send, status);
        actions.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().addAll(reply, actions);
        return card;
    }

    private void sendReply(String id, String text, Button send, Label status) {
        if (text.isEmpty()) { status.setText("Enter a reply."); status.getStyleClass().setAll("msg-error"); return; }
        send.setDisable(true);
        status.setText("Saving…"); status.getStyleClass().setAll("muted");
        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("admin_reply", text);
        patch.put("status", "replied");
        patch.put("replied_by", Session.get().displayName);
        Bg.run(() -> Supabase.update("student_feedback", patch, "id=eq." + id),
                r -> { send.setDisable(false); status.setText("Saved ✓"); status.getStyleClass().setAll("msg-ok"); },
                e -> { send.setDisable(false); status.setText("Could not save."); status.getStyleClass().setAll("msg-error"); });
    }

    private static String when(String iso) {
        if (iso == null || iso.isBlank()) return "";
        return iso.replace('T', ' ').replaceAll("\\..*$", "");
    }
    private static String orDefault(String s, String d) { return s == null || s.isBlank() ? d : s; }
    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
