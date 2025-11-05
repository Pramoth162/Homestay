import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

/*
 Homestay Booking & Reviews - Console Application
 Single-file Java implementation containing all required classes.

 How to compile & run:
 javac HomestayBookingApp.java
 java HomestayBookingApp

*/

public class HomestayBookingApp {
    private static final Scanner scanner = new Scanner(System.in);
    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    // Data stores
    private static final List<Listing> listings = new ArrayList<>();
    private static final List<Host> hosts = new ArrayList<>();
    private static final List<Guest> guests = new ArrayList<>();
    private static final List<Booking> bookings = new ArrayList<>();

    public static void main(String[] args) {
        seedSampleData();
        mainMenu();
    }

    private static void mainMenu() {
        while (true) {
            System.out.println("\n=== Homestay Booking & Reviews ===");
            System.out.println("1. Add Host");
            System.out.println("2. Add Listing");
            System.out.println("3. Add Guest");
            System.out.println("4. Create Booking");
            System.out.println("5. Record Payment");
            System.out.println("6. Cancel Booking");
            System.out.println("7. Add Review");
            System.out.println("8. Display Availability");
            System.out.println("9. Show Booking List");
            System.out.println("0. Exit");
            System.out.print("Choose an option: ");
            String opt = scanner.nextLine().trim();

            switch (opt) {
                case "1": addHost(); break;
                case "2": addListing(); break;
                case "3": addGuest(); break;
                case "4": createBooking(); break;
                case "5": recordPayment(); break;
                case "6": cancelBooking(); break;
                case "7": addReview(); break;
                case "8": displayAvailability(); break;
                case "9": showBookings(); break;
                case "0": System.out.println("Goodbye!"); return;
                default: System.out.println("Invalid option. Try again.");
            }
        }
    }

    // --- Menu actions ---

    private static void addHost() {
        System.out.print("Host name: ");
        String name = nonEmptyInput();
        System.out.print("Contact (phone/email): ");
        String contact = nonEmptyInput();
        Host h = new Host(name, contact);
        hosts.add(h);
        System.out.println("Host added - ID: " + h.getId());
    }

    private static void addListing() {
        if (hosts.isEmpty()) {
            System.out.println("No hosts available. Add a host first.");
            return;
        }
        System.out.println("Select host by ID:");
        hosts.forEach(h -> System.out.println(h.getId() + ": " + h.getName()));
        Host host = findHostById(promptInt("Host ID: "));
        if (host == null) { System.out.println("Invalid host."); return; }

        System.out.print("Title: ");
        String title = nonEmptyInput();
        System.out.print("Location: ");
        String location = nonEmptyInput();
        double pricePerNight = promptDouble("Price per night: ", 0.0, Double.MAX_VALUE);

        Listing listing = new Listing(title, location, pricePerNight, host);
        listings.add(listing);
        host.addListing(listing);
        System.out.println("Listing added - ID: " + listing.getId());
    }

    private static void addGuest() {
        System.out.print("Guest name: ");
        String name = nonEmptyInput();
        System.out.print("Contact (phone/email): ");
        String contact = nonEmptyInput();
        Guest g = new Guest(name, contact);
        guests.add(g);
        System.out.println("Guest added - ID: " + g.getId());
    }

    private static void createBooking() {
        if (listings.isEmpty() || guests.isEmpty()) {
            System.out.println("Need at least one listing and one guest to create a booking.");
            return;
        }
        System.out.println("Available Listings:");
        listings.forEach(l -> System.out.println(l.getId() + ": " + l.getTitle() + " (" + l.getLocation() + ") - " + l.getPricePerNight() + "/night - Rating: " + l.getAverageRatingStr()));
        Listing listing = findListingById(promptInt("Listing ID: "));
        if (listing == null) { System.out.println("Invalid listing."); return; }

        System.out.println("Select Guest:");
        guests.forEach(g -> System.out.println(g.getId() + ": " + g.getName()));
        Guest guest = findGuestById(promptInt("Guest ID: "));
        if (guest == null) { System.out.println("Invalid guest."); return; }

        LocalDate checkIn = promptDate("Check-in date (YYYY-MM-DD): ");
        LocalDate checkOut = promptDate("Check-out date (YYYY-MM-DD): ");
        if (!checkOut.isAfter(checkIn)) { System.out.println("Check-out must be after check-in."); return; }

        // availability check
        if (!listing.isAvailable(checkIn, checkOut)) {
            System.out.println("Listing NOT available for those dates.");
            return;
        }

        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        double amount = nights * listing.getPricePerNight();

        Booking booking = new Booking(listing, listing.getHost(), guest, checkIn, checkOut, amount);
        bookings.add(booking);
        listing.blockDates(checkIn, checkOut, booking);

        System.out.println("\nBooking created (Pending Payment):");
        System.out.println(booking.getSummary());
        System.out.println("To finalize booking, record payment (menu option 5).\n");
    }

    private static void recordPayment() {
        Booking b = selectBookingByStatus(BookingStatus.PENDING_PAYMENT);
        if (b == null) return;
        System.out.println("Recording payment for booking ID: " + b.getId());
        String method;
        while (true) {
            System.out.print("Payment method (card/cash/online): ");
            method = scanner.nextLine().trim();
            if (!method.isEmpty()) break;
            System.out.println("Method required.");
        }
        Payment p = new Payment(method, b.getAmount());
        p.setStatus(PaymentStatus.COMPLETED);
        b.setPayment(p);
        b.setStatus(BookingStatus.CONFIRMED);

        System.out.println("Payment recorded and booking CONFIRMED.");
        System.out.println(b.getSummary());
    }

    private static void cancelBooking() {
        Booking b = selectBookingByStatus(BookingStatus.CONFIRMED);
        if (b == null) return;
        System.out.println("Cancelling booking ID: " + b.getId());
        LocalDate today = LocalDate.now();
        Cancellation cancel = Cancellation.createCancellation(b, today);
        b.setStatus(BookingStatus.CANCELLED);
        b.setCancellation(cancel);
        // free up blocked dates
        b.getListing().releaseDates(b.getCheckIn(), b.getCheckOut(), b);

        System.out.println("Cancellation Summary:");
        System.out.println(cancel.getSummary());
    }

    private static void addReview() {
        // Only allow for completed bookings
        Booking b = selectBookingByStatus(BookingStatus.COMPLETED);
        if (b == null) return;
        if (!b.getCheckOut().isBefore(LocalDate.now())) {
            System.out.println("Review allowed only after completed stay (check-out before today).");
            return;
        }
        System.out.println("Add review for listing: " + b.getListing().getTitle());
        int rating = (int) promptDouble("Rating (1-5): ", 1, 5);
        System.out.print("Comment: ");
        String comment = scanner.nextLine().trim();
        Review r = new Review(b.getGuest(), rating, comment);
        b.getListing().addReview(r);
        System.out.println("Review added. Listing rating now: " + b.getListing().getAverageRatingStr());
    }

    private static void displayAvailability() {
        if (listings.isEmpty()) { System.out.println("No listings."); return; }
        System.out.println("Listings and next 30-days availability:");
        LocalDate from = LocalDate.now();
        LocalDate to = from.plusDays(30);
        for (Listing l : listings) {
            System.out.println("\n" + l.getId() + ": " + l.getTitle() + " (" + l.getLocation() + ") - " + l.getAverageRatingStr());
            l.printAvailability(from, to);
        }
    }

    private static void showBookings() {
        if (bookings.isEmpty()) { System.out.println("No bookings."); return; }
        bookings.forEach(b -> System.out.println(b.getShortSummary()));
    }

    // --- helpers & prompts ---
    private static String nonEmptyInput() {
        while (true) {
            String s = scanner.nextLine().trim();
            if (!s.isEmpty()) return s;
            System.out.print("This field is required. Please enter: ");
        }
    }

    private static int promptInt(String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = scanner.nextLine().trim();
            try { return Integer.parseInt(s); } catch (Exception e) { System.out.println("Enter a valid integer."); }
        }
    }

    private static double promptDouble(String prompt, double min, double max) {
        while (true) {
            System.out.print(prompt);
            String s = scanner.nextLine().trim();
            try {
                double v = Double.parseDouble(s);
                if (v < min || v > max) { System.out.println("Value must be between " + min + " and " + max + "."); continue; }
                return v;
            } catch (Exception e) { System.out.println("Enter a valid number."); }
        }
    }

    private static LocalDate promptDate(String prompt) {
        while (true) {
            System.out.print(prompt);
            String s = scanner.nextLine().trim();
            try {
                return LocalDate.parse(s, DT);
            } catch (Exception e) { System.out.println("Enter a valid date in YYYY-MM-DD."); }
        }
    }

    private static Host findHostById(int id) {
        return hosts.stream().filter(h -> h.getId() == id).findFirst().orElse(null);
    }
    private static Listing findListingById(int id) {
        return listings.stream().filter(l -> l.getId() == id).findFirst().orElse(null);
    }
    private static Guest findGuestById(int id) {
        return guests.stream().filter(g -> g.getId() == id).findFirst().orElse(null);
    }

    private static Booking selectBookingByStatus(BookingStatus status) {
        List<Booking> filtered = new ArrayList<>();
        for (Booking b : bookings) if (b.getStatus() == status) filtered.add(b);
        if (filtered.isEmpty()) { System.out.println("No bookings with status: " + status); return null; }
        filtered.forEach(b -> System.out.println(b.getId() + ": " + b.getShortSummary()));
        Booking b = findBookingById(promptInt("Booking ID: "));
        if (b == null || b.getStatus() != status) { System.out.println("Invalid booking selection."); return null; }
        return b;
    }

    private static Booking findBookingById(int id) {
        return bookings.stream().filter(b -> b.getId() == id).findFirst().orElse(null);
    }

    private static void seedSampleData() {
        Host h1 = new Host("Asha Home", "asha@example.com");
        Host h2 = new Host("Ravi Stay", "ravi@example.com");
        hosts.add(h1); hosts.add(h2);

        Listing l1 = new Listing("Cozy Apartment", "Mumbai", 2500.0, h1);
        Listing l2 = new Listing("Hill View Cottage", "Lonavala", 3500.0, h2);
        listings.add(l1); listings.add(l2);
        h1.addListing(l1); h2.addListing(l2);

        Guest g1 = new Guest("Sita", "sita@example.com");
        Guest g2 = new Guest("Rahul", "rahul@example.com");
        guests.add(g1); guests.add(g2);

        // Pre-existing completed booking to allow reviews demo
        Booking b = new Booking(l1, h1, g1, LocalDate.now().minusDays(10), LocalDate.now().minusDays(5), 5 * l1.getPricePerNight());
        Payment p = new Payment("card", b.getAmount()); p.setStatus(PaymentStatus.COMPLETED);
        b.setPayment(p);
        b.setStatus(BookingStatus.COMPLETED);
        l1.blockDates(b.getCheckIn(), b.getCheckOut(), b);
        bookings.add(b);

        // Add a review to l1
        l1.addReview(new Review(g1, 5, "Lovely stay!"));
    }
}

// -------------------- Model classes --------------------

class Listing {
    private static int COUNTER = 1;
    private final int id;
    private String title;
    private String location;
    private double pricePerNight;
    private Host host;
    private final List<Review> reviews = new ArrayList<>();
    // map of date -> booking that has blocked that date
    private final Map<LocalDate, Booking> blockedDates = new HashMap<>();

    public Listing(String title, String location, double pricePerNight, Host host) {
        this.id = COUNTER++;
        this.title = title;
        this.location = location;
        this.pricePerNight = pricePerNight;
        this.host = host;
    }

    public int getId() { return id; }
    public String getTitle() { return title; }
    public String getLocation() { return location; }
    public double getPricePerNight() { return pricePerNight; }
    public Host getHost() { return host; }

    public synchronized boolean isAvailable(LocalDate from, LocalDate to) {
        LocalDate d = from;
        while (d.isBefore(to)) {
            if (blockedDates.containsKey(d)) return false;
            d = d.plusDays(1);
        }
        return true;
    }

    public synchronized void blockDates(LocalDate from, LocalDate to, Booking b) {
        LocalDate d = from;
        while (d.isBefore(to)) {
            blockedDates.put(d, b);
            d = d.plusDays(1);
        }
    }

    public synchronized void releaseDates(LocalDate from, LocalDate to, Booking b) {
        LocalDate d = from;
        while (d.isBefore(to)) {
            Booking existing = blockedDates.get(d);
            if (existing != null && existing.equals(b)) blockedDates.remove(d);
            d = d.plusDays(1);
        }
    }

    public void addReview(Review r) { reviews.add(r); }

    public OptionalDouble getAverageRating() {
        return reviews.stream().mapToInt(Review::getRating).average();
    }

    public String getAverageRatingStr() {
        OptionalDouble avg = getAverageRating();
        return avg.isPresent() ? String.format("%.2f", avg.getAsDouble()) : "N/A";
    }

    public void printAvailability(LocalDate from, LocalDate to) {
        System.out.println("Dates from " + from + " to " + to + ":");
        LocalDate d = from;
        StringBuilder sb = new StringBuilder();
        while (!d.isAfter(to)) {
            sb.append(d.format(DateTimeFormatter.ISO_DATE)).append(" - ")
              .append(blockedDates.containsKey(d) ? "Booked" : "Available").append("\n");
            d = d.plusDays(1);
        }
        System.out.print(sb.toString());
    }
}

class Host {
    private static int COUNTER = 1;
    private final int id;
    private String name;
    private String contact;
    private final List<Listing> listings = new ArrayList<>();

    public Host(String name, String contact) {
        this.id = COUNTER++;
        this.name = name;
        this.contact = contact;
    }
    public int getId() { return id; }
    public String getName() { return name; }
    public String getContact() { return contact; }
    public void addListing(Listing l) { listings.add(l); }
}

class Guest {
    private static int COUNTER = 1;
    private final int id;
    private String name;
    private String contact;

    public Guest(String name, String contact) {
        this.id = COUNTER++;
        this.name = name;
        this.contact = contact;
    }
    public int getId() { return id; }
    public String getName() { return name; }
    public String getContact() { return contact; }
}

enum BookingStatus { PENDING_PAYMENT, CONFIRMED, COMPLETED, CANCELLED }
enum PaymentStatus { PENDING, COMPLETED, FAILED }

class Booking {
    private static int COUNTER = 1;
    private final int id;
    private final Listing listing;
    private final Host host;
    private final Guest guest;
    private final LocalDate checkIn;
    private final LocalDate checkOut;
    private BookingStatus status;
    private Payment payment;
    private Cancellation cancellation;
    private final double amount;

    public Booking(Listing listing, Host host, Guest guest, LocalDate checkIn, LocalDate checkOut, double amount) {
        this.id = COUNTER++;
        this.listing = listing;
        this.host = host;
        this.guest = guest;
        this.checkIn = checkIn;
        this.checkOut = checkOut;
        this.amount = amount;
        this.status = BookingStatus.PENDING_PAYMENT;
    }

    public int getId() { return id; }
    public Listing getListing() { return listing; }
    public Host getHost() { return host; }
    public Guest getGuest() { return guest; }
    public LocalDate getCheckIn() { return checkIn; }
    public LocalDate getCheckOut() { return checkOut; }
    public BookingStatus getStatus() { return status; }
    public void setStatus(BookingStatus status) { this.status = status; }
    public Payment getPayment() { return payment; }
    public void setPayment(Payment payment) { this.payment = payment; }
    public Cancellation getCancellation() { return cancellation; }
    public void setCancellation(Cancellation cancellation) { this.cancellation = cancellation; }
    public double getAmount() { return amount; }

    public String getSummary() {
        return String.format("Booking ID: %d | Listing: %s | Guest: %s | %s to %s | Nights: %d | Amount: %.2f | Status: %s",
                id, listing.getTitle(), guest.getName(), checkIn, checkOut,
                ChronoUnit.DAYS.between(checkIn, checkOut), amount, status);
    }
    public String getShortSummary() {
        return String.format("%d - %s (%s to %s) [Status: %s]", id, listing.getTitle(), checkIn, checkOut, status);
    }
}

class Payment {
    private static int COUNTER = 1;
    private final int id;
    private final String method;
    private final double amount;
    private PaymentStatus status;

    public Payment(String method, double amount) {
        this.id = COUNTER++;
        this.method = method;
        this.amount = amount;
        this.status = PaymentStatus.PENDING;
    }
    public int getId() { return id; }
    public String getMethod() { return method; }
    public double getAmount() { return amount; }
    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) { this.status = status; }
}

class Cancellation {
    private final LocalDate cancelledOn;
    private final double refundAmount;
    private final double fee;
    private final Booking booking;

    private Cancellation(Booking booking, LocalDate cancelledOn, double refundAmount, double fee) {
        this.booking = booking;
        this.cancelledOn = cancelledOn;
        this.refundAmount = refundAmount;
        this.fee = fee;
    }

    // Simple cancellation policy:
    // >14 days before check-in => full refund (0 fee)
    // 7-14 days before => 50% refund (50% fee)
    // <7 days => no refund (100% fee)
    public static Cancellation createCancellation(Booking booking, LocalDate cancelledOn) {
        long daysBefore = ChronoUnit.DAYS.between(cancelledOn, booking.getCheckIn());
        double paid = booking.getAmount();
        double refund;
        double fee;
        if (daysBefore > 14) {
            refund = paid; fee = 0;
        } else if (daysBefore >= 7) {
            refund = paid * 0.5; fee = paid * 0.5;
        } else {
            refund = 0; fee = paid;
        }
        return new Cancellation(booking, cancelledOn, refund, fee);
    }

    public String getSummary() {
        return String.format("Booking ID: %d\nCancelled on: %s\nAmount paid: %.2f\nFee: %.2f\nRefund: %.2f",
                booking.getId(), cancelledOn, booking.getAmount(), fee, refundAmount);
    }
}

class Review {
    private final Guest guest;
    private final int rating; // 1..5
    private final String comment;
    private final LocalDate date;

    public Review(Guest guest, int rating, String comment) {
        this.guest = guest;
        if (rating < 1 || rating > 5) throw new IllegalArgumentException("Rating must be 1..5");
        this.rating = rating;
        this.comment = comment;
        this.date = LocalDate.now();
    }
    public Guest getGuest() { return guest; }
    public int getRating() { return rating; }
    public String getComment() { return comment; }
    public LocalDate getDate() { return date; }
}
