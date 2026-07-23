package com.bikash.digitalhss.desktop.ui;

import com.bikash.digitalhss.desktop.ui.screens.pages.*;

import java.util.List;
import java.util.function.Supplier;

/**
 * Dashboard / sidebar menu definition, grouped into sections exactly like the
 * Android LMainActivity (Students · Marks & Results · Academics · Administration).
 * Each {@link Item} carries display metadata + a lazy {@link Page} supplier.
 */
public final class Menu {
    private Menu() {}

    public static final class Item {
        public final String title, subtitle, icon, accent;
        public final boolean adminOnly;
        public final Supplier<Page> page;

        public Item(String title, String subtitle, String icon, String accent,
                    boolean adminOnly, Supplier<Page> page) {
            this.title = title;
            this.subtitle = subtitle;
            this.icon = icon;
            this.accent = accent;
            this.adminOnly = adminOnly;
            this.page = page;
        }
        public Item(String title, String subtitle, String icon, String accent, Supplier<Page> page) {
            this(title, subtitle, icon, accent, false, page);
        }
    }

    public static final class Section {
        public final String title, accent;
        public final List<Item> items;
        public Section(String title, String accent, List<Item> items) {
            this.title = title;
            this.accent = accent;
            this.items = items;
        }
    }

    // ───────────────────────── Teacher (15 tools, 4 sections) ─────────────────────────
    public static List<Section> teacher() {
        return List.of(
                new Section("Students", "#1565C0", List.of(
                        new Item("Manage Students", "Profiles and records", "students", "#1565C0", ManageStudentsPage::new),
                        new Item("Student Details", "Full student profile", "student-details", "#7B1FA2", StudentDetailsPage::new),
                        new Item("Student Entry", "Add new records", "student-entry", "#D81B60", StudentEntryPage::new)
                )),
                new Section("Marks & Results", "#00897B", List.of(
                        new Item("Enter Marks", "Subject mark entry", "marks", "#00897B", EnterMarksPage::new),
                        new Item("Mark Entry", "Ledger marks", "mark-entry", "#795548", MarkEntryPage::new),
                        // Admin-only — same as web portal (Marking / Controller)
                        new Item("Marking", "Subject mark settings", "marking", "#558B2F", true, MarkingPage::new),
                        new Item("Record View", "Class 11/12 ledger", "record-view", "#00838F", RecordViewPage::new),
                        new Item("Class 11 Results", "Class 11 filtered ledger", "record-view", "#0077B6", () -> new RecordViewPage("11")),
                        new Item("Class 12 Results", "Class 12 filtered ledger", "record-view", "#023E8A", () -> new RecordViewPage("12")),
                        new Item("Complete Result", "All classes summary view", "reports", "#7209B7", CompleteResultPage::new),
                        new Item("View Reports", "Class analytics", "reports", "#2E7D32", ReportsPage::new),
                        new Item("Controller", "Publish & marksheet settings", "controller", "#455A64", true, ControllerPage::new)
                )),
                new Section("Academics", "#E58A00", List.of(
                        new Item("Assign Subjects", "Class allocation", "assign", "#E58A00", AssignSubjectsPage::new),
                        new Item("Manage Subjects", "Add, rename, delete", "subjects", "#00838F", ManageSubjectsPage::new),
                        new Item("Manage Classes", "Sections and groups", "classes", "#0F6CBD", ClassesPage::new)
                )),
                new Section("Administration", "#7C3AED", List.of(
                        new Item("Activity Log", "Mark change records", "log", "#0F766E", ActivityLogPage::new),
                        new Item("Feedback Replies", "Complaints and responses", "inbox", "#7C3AED", true, FeedbackInboxPage::new),
                        new Item("Teacher Access", "Grant mark-entry rights", "teacher", "#1565C0", true, TeacherAccessPage::new)
                ))
        );
    }

    /** The app is teacher-only; kept for call-site compatibility. */
    public static List<Section> forRole(boolean teacher) {
        return teacher();
    }
}
