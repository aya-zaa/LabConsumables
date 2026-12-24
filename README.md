<div align="center">

# 🧪 Lab Consumables Management System

**نظام إدارة مستهلكات مخابر الأعمال التطبيقية**

A bilingual (Arabic / English) desktop application for managing the consumables
of university teaching laboratories: products, sealed and opened packages,
TP (practical work) rooms and sessions, allocations, returns, stock alerts
and consumption reports.

![Java](https://img.shields.io/badge/Java-25-orange)
![Swing](https://img.shields.io/badge/UI-Java%20Swing%20%2B%20FlatLaf-087E8B)
![MySQL](https://img.shields.io/badge/Database-MySQL%20(XAMPP)-42B7AE)
![NetBeans](https://img.shields.io/badge/IDE-NetBeans%2027-063B46)

</div>

---

## 📸 Screenshots

| Login — تسجيل الدخول | Products & stock — المنتجات والمخزون |
|---|---|
| ![Login](docs/images/login.jpg) | ![Products](docs/images/products.jpg) |

| Technician workspace — فضاء التقني |
|---|
| ![Technician workspace](docs/images/technician.jpg) |

## ✨ Features

- **Role-based login** — each account opens its own workspace:
  - **Laboratory Engineer** — dashboard, products & stock, TP rooms, alerts & reports.
  - **Laboratory Technician** — dashboard, TP sessions, packages, returns.
- **Two-level stock for packaged products** — sealed packages plus every opened
  package with its own remaining quantity. Total stock is always computed as
  `sealed × content per package + Σ remaining in opened packages`.
- **TP session workflow** — create a session (date/time, teacher, student group,
  room), allocate products from an opened package or by opening a sealed one,
  then register the remaining/returned quantities at the end; consumption and
  stock are updated automatically and the session closes.
- **Validation with clear reasons** — expired products cannot be allocated,
  quantities cannot exceed what is available, returns cannot exceed what was
  allocated, and invalid input is rejected with an explanatory message.
- **Alerts** — low stock (below the minimum threshold) and expired or
  soon-to-expire products.
- **Consumption reports** — grouped by product, teacher, group or room,
  exportable to CSV.
- **Search & filtering** on products, rooms, sessions and packages.
- **Arabic / English interface** with full RTL support, in a modern
  *Scientific Teal* design (FlatLaf + Cairo font). All screens are genuine
  NetBeans GUI Builder forms, editable in the Design tab, and every button
  has its own NetBeans event handler.
- **Zero-configuration database** — on first run the application creates the
  MySQL database, all tables and starter data automatically; later runs reuse
  the same database, and deleted starter data never comes back.

## 🛠️ Tech stack

| Layer | Technology |
|---|---|
| Language | Java 25 |
| UI | Java Swing + [FlatLaf](https://www.formdev.com/flatlaf/) 3.8, Cairo font |
| Database | MySQL (via XAMPP), MySQL Connector/J 8.4 |
| Build | Maven |
| IDE | Apache NetBeans 27 |

## 🚀 Getting started

### Prerequisites

- JDK 25 (or any JDK supported by the Maven compiler release in `pom.xml`)
- [XAMPP](https://www.apachefriends.org/) with MySQL
- Apache NetBeans (recommended) or Maven

### Run

1. Start **MySQL** from the XAMPP Control Panel (Apache is not needed).
2. Clone the repository and open the project in NetBeans.
3. Press **Run** (F6). Maven downloads the dependencies automatically.
4. On the first run, the application creates the `lab_consumables` database,
   its tables and the starter data by itself — nothing to import manually.

### Starter accounts

| Role | Username | Password |
|---|---|---|
| Laboratory Engineer — آية زعنوني | `ayazaanouni` | `ayazaanouni` |
| Laboratory Technician — إسراء بن علية | `israabenalia` | `israabenalia` |

The role is determined automatically from the account: the engineer sees the
engineer workspace and the technician sees the technician workspace.

> Database connection defaults: `localhost:3306`, user `root`, empty password.
> They can be overridden with the `LAB_DB_HOST`, `LAB_DB_PORT`, `LAB_DB_USER`
> and `LAB_DB_PASSWORD` environment variables.

## 🗂️ Project structure

```
src/main/java/com/mycompany/labconsumables/
├── LabConsumables.java      # Entry point (theme + database init + login)
├── view/                    # NetBeans GUI Builder forms (.form + .java)
│   ├── LoginFrame           # Sign-in
│   ├── MainDashboardFrame   # Shell: sidebar, top bar, role menus
│   ├── EngineerDashboardPanel / ProductsPanel / RoomsPanel / AlertsReportsPanel
│   ├── TechnicianDashboardPanel / SessionsPanel / PackagesPanel / ReturnsPanel
│   ├── ProductDialog / RoomDialog / SessionDialog
│   ├── AllocateDialog / CloseSessionDialog
│   └── UiLogic.java         # Wiring between the forms and the database
├── dao/                     # UserDao, LabDao (all SQL operations)
├── db/                      # Connection + automatic schema/seed creation
├── model/                   # User, Product, Room, Session, Allocation, ...
└── util/                    # Theme, i18n (Arabic/English), styled dialogs,
                             # password hashing, current session
src/main/resources/
├── fonts/                   # Cairo (Regular + Bold)
├── images/                  # Application logo
└── i18n/                    # messages_ar.properties / messages_en.properties
```

## 👩‍💻 Authors

- **Aya Zaanouni** — [@aya-zaa](https://github.com/aya-zaa)
- **Israa Benalia** — [@israaweb](https://github.com/israaweb)

Graduation project — Laghouat University, Algeria.

## 📄 License

This project was developed for academic purposes.
