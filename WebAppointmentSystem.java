import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

public class WebAppointmentSystem {
    enum Specialization { CARDIOLOGY, DERMATOLOGY, NEUROLOGY, ORTHOPEDICS, GENERAL }

    static class Doctor {
        final short id;
        final String name;
        final Specialization specialization;
        Doctor(short id, String name, Specialization spec) {
            this.id = id; this.name = name; this.specialization = spec;
        }
    }

    static class Appointment {
        final int appointmentId;
        final short doctorId;
        final long epochMinutes;
        final String patientName;
        Appointment(int id, short docId, long epochMinutes, String patient) {
            this.appointmentId = id; this.doctorId = docId;
            this.epochMinutes = epochMinutes; this.patientName = patient.trim().intern();
        }
        LocalDateTime getDateTime() {
            return LocalDateTime.ofEpochSecond(epochMinutes * 60, 0, ZoneOffset.UTC);
        }
    }

    private static final Map<Short, Doctor> doctors = new HashMap<>();
    private static final List<Appointment> appointments = new ArrayList<>(500);
    private static int nextAppId = 1001;
    private static short nextDocId = 1;
    private static final Path DOCTORS_FILE = Paths.get("doctors.csv");
    private static final Path APPOINTMENTS_FILE = Paths.get("appointments.csv");
    private static final DateTimeFormatter DISPLAY_FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy hh:mm a");

    public static void main(String[] args) throws IOException {
        loadData();
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);

        // Serve index.html
        server.createContext("/", exchange -> {
            byte[] html = Files.readAllBytes(Paths.get("index.html"));
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.sendResponseHeaders(200, html.length);
            exchange.getResponseBody().write(html);
            exchange.close();
        });

        // Doctors API
        server.createContext("/api/doctors", exchange -> {
            if ("GET".equals(exchange.getRequestMethod())) {
                StringBuilder json = new StringBuilder("[");
                int i = 0;
                for (Doctor d : doctors.values()) {
                    if (i++ > 0) json.append(",");
                    json.append(String.format("{\"id\":%d,\"name\":\"%s\",\"spec\":\"%s\"}", d.id, d.name, d.specialization));
                }
                json.append("]");
                sendResponse(exchange, 200, "application/json", json.toString());
            } else if ("POST".equals(exchange.getRequestMethod())) {
                Map<String, String> params = parseForm(exchange);
                String name = params.getOrDefault("name", "").trim();
                if (!name.matches("^[a-zA-Z.\\s-]{2,50}$")) {
                    sendResponse(exchange, 400, "text/plain", "Invalid name. Use letters only.");
                    return;
                }
                Specialization spec = Specialization.valueOf(params.getOrDefault("spec", "GENERAL"));
                doctors.put(nextDocId, new Doctor(nextDocId++, name, spec));
                saveDoctors();
                sendResponse(exchange, 200, "text/plain", "Doctor added successfully!");
            }
        });

        // Appointments API
        server.createContext("/api/appointments", exchange -> {
            String method = exchange.getRequestMethod();
            if ("GET".equals(method)) {
                StringBuilder json = new StringBuilder("[");
                for (int i = 0; i < appointments.size(); i++) {
                    Appointment a = appointments.get(i);
                    Doctor d = doctors.get(a.doctorId);
                    if (i > 0) json.append(",");
                    json.append(String.format("{\"id\":%d,\"patient\":\"%s\",\"doctor\":\"%s\",\"spec\":\"%s\",\"dateTime\":\"%s\"}",
                            a.appointmentId, a.patientName, d != null ? d.name : "Unknown",
                            d != null ? d.specialization : "N/A", a.getDateTime().format(DISPLAY_FMT)));
                }
                json.append("]");
                sendResponse(exchange, 200, "application/json", json.toString());
            } else if ("POST".equals(method)) {
                Map<String, String> params = parseForm(exchange);
                try {
                    short docId = Short.parseShort(params.get("doctorId"));
                    String patient = params.getOrDefault("patient", "").trim();
                    if (!patient.matches("^[a-zA-Z.\\s-]{2,50}$")) {
                        sendResponse(exchange, 400, "text/plain", "Invalid patient name.");
                        return;
                    }
                    LocalDateTime dt = LocalDateTime.of(LocalDate.parse(params.get("date")), LocalTime.parse(params.get("time")));
                    long reqMin = dt.toEpochSecond(ZoneOffset.UTC) / 60;
                    for (Appointment a : appointments) {
                        if (a.doctorId == docId && a.epochMinutes == reqMin) {
                            sendResponse(exchange, 409, "text/plain", "Slot unavailable! Doctor already booked.");
                            return;
                        }
                    }
                    appointments.add(new Appointment(nextAppId++, docId, reqMin, patient));
                    saveAppointments();
                    sendResponse(exchange, 200, "text/plain", "Appointment booked!");
                } catch (Exception e) {
                    sendResponse(exchange, 400, "text/plain", "Please fill all date, time, and name fields.");
                }
            } else if ("DELETE".equals(method)) {
                String query = exchange.getRequestURI().getQuery();
                int id = Integer.parseInt(query.split("=")[1]);
                appointments.removeIf(a -> a.appointmentId == id);
                saveAppointments();
                sendResponse(exchange, 200, "text/plain", "Cancelled");
            }
        });

        server.start();
        System.out.println("Web App running! Open your browser to: http://localhost:8080");
    }

    private static void sendResponse(HttpExchange ex, int code, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type + "; charset=UTF-8");
        ex.sendResponseHeaders(code, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private static Map<String, String> parseForm(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Map<String, String> map = new HashMap<>();
        for (String pair : body.split("&")) {
            String[] kv = pair.split("=");
            if (kv.length == 2) map.put(URLDecoder.decode(kv[0], StandardCharsets.UTF_8), URLDecoder.decode(kv[1], StandardCharsets.UTF_8));
        }
        return map;
    }

    private static void loadData() {
        if (Files.exists(DOCTORS_FILE)) {
            try (BufferedReader br = Files.newBufferedReader(DOCTORS_FILE)) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (line.isBlank()) continue;
                    String[] p = line.split(",");
                    short id = Short.parseShort(p[0]);
                    doctors.put(id, new Doctor(id, p[1], Specialization.valueOf(p[2])));
                    if (id >= nextDocId) nextDocId = (short) (id + 1);
                }
            } catch (IOException ignored) {}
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
                    String[] p = line.split(",");
                    int appId = Integer.parseInt(p[0]);
                    appointments.add(new Appointment(appId, Short.parseShort(p[1]), Long.parseLong(p[2]), p[3]));
                    if (appId >= nextAppId) nextAppId = appId + 1;
                }
            } catch (IOException ignored) {}
        }
    }

    private static void saveDoctors() {
        try (BufferedWriter bw = Files.newBufferedWriter(DOCTORS_FILE)) {
            for (Doctor d : doctors.values()) bw.write(d.id + "," + d.name + "," + d.specialization + "\n");
        } catch (IOException ignored) {}
    }

    private static void saveAppointments() {
        try (BufferedWriter bw = Files.newBufferedWriter(APPOINTMENTS_FILE)) {
            for (Appointment a : appointments) bw.write(a.appointmentId + "," + a.doctorId + "," + a.epochMinutes + "," + a.patientName + "\n");
        } catch (IOException ignored) {}
    }
}