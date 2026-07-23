import csv, os

# Partner Center listing import for MSI/EXE apps expects the EXPORTED template
# shape: columns = Field, Type, <one per selected language>; rows = fields.
# Docs: learn.microsoft.com/en-us/windows/apps/publish/publish-your-app/msi/import-and-export-store-listings
#
# The Store listing currently has only English selected, so only an "English"
# column is emitted. To add Nepali: enable the language on the Store listing
# page first, then set USE_NEPALI = True and re-run.
USE_NEPALI = False

# Writes into the repo's store-assets folder, next to the screenshots it references.
out_dir = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "store-assets")
os.makedirs(out_dir, exist_ok=True)

TEXT = "Text"
PATH = "Relative path"

desc_en = (
    "Digital HSS is the official teacher portal desktop application for Haraiya Secondary School (HSS), "
    "Kanchan-3, Haraiya, Nepal.\n\n"
    "Designed for teachers and school administrators, the app provides fast and secure access to student "
    "academic records across all class levels from a clean, modern interface.\n\n"
    "Search Class 1-9 student records by class and roll number to instantly view complete marks ledgers "
    "and grade sheets. For Class 11-12, view detailed academic marksheets including subject-wise marks, "
    "FGPA (Final Grade Point Average), optional subject selections, and class rankings.\n\n"
    "Filter by class level, department (Education, Management, or Technical), and student name or roll "
    "number. Export any result summary as a PDF file for printing or record-keeping.\n\n"
    "The full teaching toolkit is organized in the sidebar: manage student profiles, enter and save "
    "subject marks, configure grading and subject settings, assign subjects to classes and teachers, "
    "manage classes, review the marks activity log, and reply to student feedback.\n\n"
    "NOTE: This application is intended exclusively for authorized teachers and administrative staff of "
    "Haraiya Secondary School. Student data is private and access is role-controlled."
)

desc_ne = (
    "Digital HSS haraaiya madhyamik vidyaalay (HSS), Kanchan-3, Haraaiya, Nepal ko adhikarik shikshak portal desktop anuprayog ho.\n\n"
    "Shikshakaharu ra vidyaalay prashasakaharu ko lagi design gariyeko yo anuprayogale sabai kaksha starharuma "
    "vidyaarthi shaishik rekordharuma drut ra surakshit pahunch pradaan gardachha.\n\n"
    "Kaksha 1-9 ka vidyaarthiharuko anka taalikaa ra grade sheet kaksha ra roll number dwaaraa khojnuhos. "
    "Kaksha 11-12 ka vidyaarthiharuko FGPA, aichhhik vishay, ra kaksha shreni sahit ankapattra heernuhos.\n\n"
    "Natiijaa saaraansh PDF maaa niryaat garnuhos.\n\n"
    "Sidebar maa purna shikshan toolkit chha: vidyaarthi profile vyavasthapan, vishay anka pravishti, "
    "grading ra vishay setting, kaksha ra shikshakharulai vishay assign, kaksha vyavasthapan, "
    "anka parivartan log, ra vidyaarthi feedback ko jawaaf.\n\n"
    "Note: Yo anuprayog Haraaiya Madhyamik Vidyaalayakaa adhikrut shikshak ra prashasanik karmachariharu ko laagi maatra ho."
)

features_en = [
    "Search Class 1-9 student records by class and roll number",
    "View complete marks ledger and grade sheet for Class 1-9",
    "View Class 11-12 academic marksheet with FGPA and class ranking",
    "Filter by class level, department, student name or roll number",
    "Export result summaries as PDF for printing or record-keeping",
    "Support for Education, Management, and Technical departments",
    "Track optional subject I and optional subject II selections",
    "Real-time data from school cloud database",
    "Role-based access control - teacher credentials required",
    "Organized sidebar - Students, Marks and Results, Academics, Administration",
    "Add, edit and manage student profiles by class",
    "Manage subjects and classes - add, rename, delete",
]

features_ne = [
    "Kaksha ra roll number dwaaraa kaksha 1-9 vidyaarthi rekord khojnuhos",
    "Kaksha 1-9 ko purn anka taalika ra grade sheet hernuhos",
    "FGPA ra kaksha shreni sahit kaksha 11-12 ko ankapattra hernuhos",
    "Kaksha, vibhaag, naam va roll number dwaaraa filter garnuhos",
    "Natiijaa saaraansh PDF maa niryaat garnuhos",
    "Shiksha, Vyavasthapan ra Prabidhi vibhaag samarthan",
    "Aichhhik vishay I ra II track garnuhos",
    "Vidyaalay cloud database baat real-time data",
    "Bhumika-aadhaarit pahunch - shikshak pramaanpatra aavashyak",
    "Vyavasthit sidebar - Vidyaarthi, Anka ra Natija, Shaishik, Prashasan",
    "Kaksha anusaar vidyaarthi profile thapne, sampaadan ra vyavasthapan garne",
    "Vishay ra kaksha vyavasthapan - thapne, naam pherne, hataaune",
]

# Genuine app captures (1920x1080) rendered from v4.15.1 — see DesktopAppNative/store-assets.
# Files sit next to this .csv, so the relative path is just the filename.
screenshots = [
    "01-login.png",
    "02-manage-students.png",
    "03-enter-marks.png",
    "04-manage-subjects.png",
    "05-manage-classes.png",
]

search_terms = [
    "school management", "student records", "teacher portal",
    "marks ledger", "Nepal school", "academic results", "grade sheet",
]

req_min_en = ["Windows 10 (64-bit) or later", "4 GB RAM",
              "150 MB available disk space", "Internet connection for data sync"]
req_min_ne = ["Windows 10 (64-bit) vaa pachilllo", "4 GB RAM",
              "150 MB khali disk space", "Data sync ko laagi internet connection"]
req_rec_en = ["Windows 11 (64-bit)", "8 GB RAM", "SSD storage", "Stable broadband connection"]
req_rec_ne = ["Windows 11 (64-bit)", "8 GB RAM", "SSD storage", "Sthir broadband connection"]

# First-time submission: Microsoft says to leave "What's new" blank. For future
# app updates, describe the changes here (limit 1,500 chars).
whatsnew_en = ""
whatsnew_ne = ""

short_en = "Teacher portal for student record management at Haraiya Secondary School, Nepal."
short_ne = "Haraaiya Madhyamik Vidyaalay ka shikshakaharu ko laagi vidyaarthi rekord vyavasthapan portal."

license_terms = "Licensed for use exclusively by authorized staff of Haraiya Secondary School."
copyright_ = "Copyright 2025 Haraiya Secondary School"
developed_by = "Haraiya Secondary School"


def pad(values, n):
    return values + [""] * (n - len(values))


def rows_for(lang_en: bool):
    """English/Nepali column values, in the exact row order of the exported
    Partner Center template (the importer validates fields positionally)."""
    feats = features_en if lang_en else features_ne
    return (
        # ProductName must be a name reserved for the app in Partner Center.
        [("ProductName", TEXT, "DigitalHSS"),
         ("Description", TEXT, desc_en if lang_en else desc_ne),
         ("WhatsNew", TEXT, whatsnew_en if lang_en else whatsnew_ne)]
        + [(f"ProductFeatures{i+1}", TEXT, v) for i, v in enumerate(pad(feats, 20))]
        + [("ShortDescription", TEXT, short_en if lang_en else short_ne)]
        + [(f"SearchTerms{i+1}", TEXT, v) for i, v in enumerate(pad(search_terms, 7))]
        + [("Applicable license terms", TEXT, license_terms),
           ("Copyright", TEXT, copyright_),
           ("DevelopedBy", TEXT, developed_by)]
        + [(f"RequirementsMinimum{i+1}", TEXT, v)
           for i, v in enumerate(pad(req_min_en if lang_en else req_min_ne, 11))]
        + [(f"RequirementsRecommended{i+1}", TEXT, v)
           for i, v in enumerate(pad(req_rec_en if lang_en else req_rec_ne, 11))]
        # 1:1 box art (required) and 2:3 poster art (recommended); both are
        # generated assets — see make_boxart.py (Downloads) and make_poster_art.py.
        + [("StoreLogos1", PATH, "box_art.png"),
           ("StoreLogos2", PATH, "poster_art.png")]
        + [(f"Screenshots{i+1}", PATH, v) for i, v in enumerate(pad(screenshots, 10))]
    )


headers = ["Field", "Type", "English"] + (["Nepali"] if USE_NEPALI else [])
en_rows = rows_for(lang_en=True)
ne_rows = rows_for(lang_en=False)

out_path = os.path.join(out_dir, "listing.csv")
with open(out_path, "w", newline="", encoding="utf-8-sig") as f:
    writer = csv.writer(f, quoting=csv.QUOTE_ALL)
    writer.writerow(headers)
    for i, (field, ftype, value_en) in enumerate(en_rows):
        row = [field, ftype, value_en]
        if USE_NEPALI:
            row.append(ne_rows[i][2])
        writer.writerow(row)

print(f"Written: {out_path}")
print(f"Size: {os.path.getsize(out_path)} bytes")
print(f"Rows: {len(en_rows)} fields, languages: {headers[2:]}")
