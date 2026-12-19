import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

enum Specialization {
    CARDIOLOGY, DERMATOLOGY, NEUROLOGY, ORTHOPEDICS, GENERAL
}

class Doctor {
    final short id;
    final String name;
    final Specialization specialization;

    public Doctor(short id, String name, Specialization specialization) {
        this.id = id;
        this.name = name;
        this.specialization = specialization;
    }
}

class Appointment {
    final int appointmentId;
    final short doctorId;
    final long epochMinutes;
    final String patientName;

    public Appointment(int appointmentId, short doctorId, LocalDateTime dateTime, String patientName) {
        this.appointmentId = appointmentId;
        this.doctorId = doctorId;
        this.epochMinutes = dateTime.toEpochSecond(ZoneOffset.UTC) / 60;
        this.patientName = patientName.trim().intern();
    }

    public Appointment(int appointmentId, short doctorId, long epochMinutes, String patientName) {
        this.appointmentId = appointmentId;
        this.doctorId = doctorId;
        this.epochMinutes = epochMinutes;
        this.patientName = patientName.trim().intern();
    }

    public LocalDateTime getDateTime() {
        return LocalDateTime.ofEpochSecond(epochMinutes * 60, 0, ZoneOffset.UTC);
    }
}

public class AppointmentSystem {
    private static final Map<Short, Doctor> doctors = new HashMap<>();
    private static final List<Appointment> appointments = new ArrayList<>(500);
    private static int nextAppId = 1001;
    private static short nextDocId = 1;

    private static final Path DOCTORS_FILE = Paths.get("doctors.csv");
    private static final Path APPOINTMENTS_FILE = Paths.get("appointments.csv");

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter DISPLAY_FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy hh:mm a");

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);
        loadData();

        System.out.println("====================================================");
        System.out.println("   MEMORY-EFFICIENT DOCTOR APPOINTMENT SYSTEM");
        System.out.println("====================================================");

        while (true) {
            System.out.println("\n--- MAIN MENU ---");
            System.out.println("1. View All Doctors");
            System.out.println("2. Add New Doctor");
            System.out.println("3. Book Appointment");
            System.out.println("4. View All Appointments");
            System.out.println("5. Search Appointments by Doctor");
            System.out.println("6. Cancel Appointment");
            System.out.println("7. Exit");
            System.out.print("Choose an option (1-7): ");

            String choice = scanner.nextLine().trim();

            switch (choice) {
                case "1" -> viewDoctors();
                case "2" -> addDoctor(scanner);
                case "3" -> bookAppointment(scanner);
                case "4" -> viewAppointments();
                case "5" -> searchByDoctor(scanner);
                case "6" -> cancelAppointment(scanner);
                case "7" -> {
                    saveData();
                    System.out.println("Data saved. Exiting system. Goodbye!");
                    scanner.close();
                    return;
                }
                default -> System.out.println("Invalid option. Please enter 1-7.");
            }
        }
    }

    private static void loadData() {
        if (Files.exists(DOCTORS_FILE)) {
            try (BufferedReader br = Files.newBufferedReader(DOCTORS_FILE)) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.isBlank()) continue;
                    String[] parts = line.split(",");
                    short id = Short.parseShort(parts[0]);
                    doctors.put(id, new Doctor(id, parts[1], Specialization.valueOf(parts[2])));
                    if (id >= nextDocId) nextDocId = (short) (id + 1);
                }
            } catch (IOException e) {
                System.out.println("Warning: Could not load doctors.csv");
            }
        } else {
            doctors.put(nextDocId, new Doctor(nextDocId++, "Dr. Priya Nair", Specialization.CARDIOLOGY));
            doctors.put(nextDocId, new Doctor(nextDocId++, "Dr. Arjun Rao", Specialization.ORTHOPEDICS));
            doctors.put(nextDocId, new Doctor(nextDocId++, "Dr. Meera Krishnan", Specialization.DERMATOLOGY));
            saveDoctors();
        }

        if (Files.exists(APPOINTMENTS_FILE)) {
            try (BufferedReader br = Files.newBufferedReader(APPOINTMENTS_FILE)) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.isBlank()) continue;
                    String[] parts = line.split(",");
                    int appId = Integer.parseInt(parts[0]);
                    short docId = Short.parseShort(parts[1]);
                    long epochMins = Long.parseLong(parts[2]);
                    appointments.add(new Appointment(appId, docId, epochMins, parts[3]));
                    if (appId >= nextAppId) nextAppId = appId + 1;
                }
            } catch (IOException e) {
                System.out.println("Warning: Could not load appointments.csv");
            }
        }
    }
    private static void saveData() {
        saveDoctors();
        saveAppointments();
    }

    private static void saveDoctors() {
        try (BufferedWriter bw = Files.newBufferedWriter(DOCTORS_FILE)) {
            for (Doctor d : doctors.values()) {
                bw.write(d.id + "," + d.name.replace(",", " ") + "," + d.specialization);
                bw.newLine();
            }
        } catch (IOException e) {
            System.out.println("Error saving doctors.csv: " + e.getMessage());
        }
    }

    private static void saveAppointments() {
        try (BufferedWriter bw = Files.newBufferedWriter(APPOINTMENTS_FILE)) {
            for (Appointment a : appointments) {
                bw.write(a.appointmentId + "," + a.doctorId + "," + a.epochMinutes + "," + a.patientName.replace(",", " "));
                bw.newLine();
            }
        } catch (IOException e) {
            System.out.println("Error saving appointments.csv: " + e.getMessage());
        }
    }

    private static boolean isValidName(String name) {
        return name != null && name.matches("^[a-zA-Z.\\s-]{2,50}$");
    }

    private static void viewDoctors() {
        System.out.println("\n--- AVAILABLE DOCTORS ---");
        for (Doctor d : doctors.values()) {
            System.out.printf("ID: %d | %-20s | Specialization: %s%n", d.id, d.name, d.specialization);
        }
    }

    private static void addDoctor(Scanner scanner) {
        System.out.print("Enter Doctor's Name: ");
        String name = scanner.nextLine().trim();
        if (!isValidName(name)) {
            System.out.println("Error: Invalid name. Use letters only (e.g., Dr. Kavya).");
            return;
        }

        System.out.println("Select Specialization: 1.CARDIOLOGY  2.DERMATOLOGY  3.NEUROLOGY  4.ORTHOPEDICS  5.GENERAL");
        System.out.print("Choice (1-5): ");
        Specialization spec = switch (scanner.nextLine().trim()) {
            case "1" -> Specialization.CARDIOLOGY;
            case "2" -> Specialization.DERMATOLOGY;
            case "3" -> Specialization.NEUROLOGY;
            case "4" -> Specialization.ORTHOPEDICS;
            case "5" -> Specialization.GENERAL;
            default -> {
                System.out.println("Invalid choice. Defaulting to GENERAL.");
                yield Specialization.GENERAL;
            }
        };

        Doctor newDoc = new Doctor(nextDocId, name, spec);
        doctors.put(nextDocId++, newDoc);
        saveDoctors();
        System.out.println("Added " + name + " with ID: " + newDoc.id);
    }

    private static void bookAppointment(Scanner scanner) {
        viewDoctors();
        try {
            System.out.print("\nEnter Doctor ID: ");
            short docId = Short.parseShort(scanner.nextLine().trim());
            Doctor doc = doctors.get(docId);

            if (doc == null) {
                System.out.println("Error: Doctor ID does not exist.");
                return;
            }

            System.out.print("Enter Patient Name: ");
            String patientName = scanner.nextLine().trim();
            if (!isValidName(patientName)) {
                System.out.println("Error: Invalid patient name. Use letters only.");
                return;
            }

            System.out.print("Enter Date (YYYY-MM-DD, e.g., 2026-12-20): ");
            LocalDate date = LocalDate.parse(scanner.nextLine().trim(), DATE_FMT);

            System.out.print("Enter Time (24-hr HH:MM, e.g., 14:30): ");
            LocalTime time = LocalTime.parse(scanner.nextLine().trim(), TIME_FMT);

            LocalDateTime dateTime = LocalDateTime.of(date, time);
            long requestedMinute = dateTime.toEpochSecond(ZoneOffset.UTC) / 60;

            for (Appointment app : appointments) {
                if (app.doctorId == docId && app.epochMinutes == requestedMinute) {
                    System.out.println("Slot unavailable! " + doc.name + " is already booked at that time.");
                    return;
                }
            }

            Appointment newApp = new Appointment(nextAppId++, docId, dateTime, patientName);
            appointments.add(newApp);
            saveAppointments();
            System.out.println("Success! Appointment booked and saved. ID: " + newApp.appointmentId);

        } catch (NumberFormatException e) {
            System.out.println("Error: Invalid Doctor ID format.");
        } catch (DateTimeParseException e) {
            System.out.println("Error: Invalid Date or Time format. Use YYYY-MM-DD and HH:MM.");
        }
    }

    private static void viewAppointments() {
        System.out.println("\n--- ALL SCHEDULED APPOINTMENTS ---");
        if (appointments.isEmpty()) {
            System.out.println("No appointments scheduled.");
            return;
        }
        for (Appointment app : appointments) {
            Doctor doc = doctors.get(app.doctorId);
            String docName = (doc != null) ? doc.name : "Unknown Doctor";
            String spec = (doc != null) ? doc.specialization.name() : "N/A";
            System.out.printf("App ID: %d | Patient: %-15s | Doctor: %-18s (%s) | Date/Time: %s%n",
                    app.appointmentId, app.patientName, docName, spec,
                    app.getDateTime().format(DISPLAY_FMT));
        }
    }

    private static void searchByDoctor(Scanner scanner) {
        viewDoctors();
        System.out.print("Enter Doctor ID to filter: ");
        try {
            short docId = Short.parseShort(scanner.nextLine().trim());
            if (!doctors.containsKey(docId)) {
                System.out.println("Error: Doctor ID " + docId + " does not exist.");
                return;
            }
            boolean found = false;
            for (Appointment app : appointments) {
                if (app.doctorId == docId) {
                    System.out.printf("App ID: %d | Patient: %-15s | Date/Time: %s%n",
                            app.appointmentId, app.patientName, app.getDateTime().format(DISPLAY_FMT));
                    found = true;
                }
            }
            if (!found) System.out.println("No appointments found for " + doctors.get(docId).name + ".");
        } catch (NumberFormatException e) {
            System.out.println("Error: Invalid ID format.");
        }
    }

    private static void cancelAppointment(Scanner scanner) {
        System.out.print("Enter Appointment ID to cancel: ");
        try {
            int appId = Integer.parseInt(scanner.nextLine().trim());
            boolean removed = appointments.removeIf(app -> app.appointmentId == appId);
            if (removed) {
                saveAppointments();
                System.out.println("Appointment " + appId + " cancelled and removed from file.");
            } else {
                System.out.println("Appointment ID not found.");
            }
        } catch (NumberFormatException e) {
            System.out.println("Error: Invalid Appointment ID.");
        }
    }
}