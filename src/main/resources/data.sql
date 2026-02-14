-- ============================================================
-- SEED DATA for Movie Booking System (H2 in-memory)
-- Loaded after Hibernate DDL via spring.jpa.defer-datasource-initialization=true
-- ============================================================

-- USERS
INSERT INTO users (id, name, email, phone, created_at)
VALUES ('user-001', 'Aaditya Kumar', 'aaditya@example.com', '9876543210', CURRENT_TIMESTAMP);

INSERT INTO users (id, name, email, phone, created_at)
VALUES ('user-002', 'Mayank Baid', 'mayank@example.com', '9876543211', CURRENT_TIMESTAMP);

INSERT INTO users (id, name, email, phone, created_at)
VALUES ('user-003', 'Priya Patel', 'priya@example.com', '9876543212', CURRENT_TIMESTAMP);

-- VENUES
INSERT INTO venues (id, name, address, city, total_seats, created_at)
VALUES ('venue-001', 'PVR Cinemas - Phoenix Mall', 'Lower Parel, Mumbai', 'Mumbai', 200, CURRENT_TIMESTAMP);

INSERT INTO venues (id, name, address, city, total_seats, created_at)
VALUES ('venue-002', 'INOX - Nariman Point', 'Nariman Point, Mumbai', 'Mumbai', 150, CURRENT_TIMESTAMP);

-- EVENTS (Movies) with metadata fields
INSERT INTO events (id, name, description, venue_id, total_seats, available_seats, date_time, type, price_per_seat, language, genre, duration_minutes, created_at, version)
VALUES ('event-001', 'The Dark Knight Rises', 'The epic conclusion to the Dark Knight trilogy.', 'venue-001', 20, 20, DATEADD('DAY', 3, CURRENT_TIMESTAMP), 'MOVIE', 350.00, 'English', 'Action/Thriller', 164, CURRENT_TIMESTAMP, 0);

INSERT INTO events (id, name, description, venue_id, total_seats, available_seats, date_time, type, price_per_seat, language, genre, duration_minutes, created_at, version)
VALUES ('event-002', 'Inception', 'A mind-bending thriller by Christopher Nolan.', 'venue-001', 20, 20, DATEADD('DAY', 5, CURRENT_TIMESTAMP), 'MOVIE', 300.00, 'English', 'Sci-Fi/Thriller', 148, CURRENT_TIMESTAMP, 0);

INSERT INTO events (id, name, description, venue_id, total_seats, available_seats, date_time, type, price_per_seat, language, genre, duration_minutes, created_at, version)
VALUES ('event-003', 'Interstellar', 'A journey beyond the stars.', 'venue-002', 15, 15, DATEADD('DAY', 7, CURRENT_TIMESTAMP), 'MOVIE', 400.00, 'English', 'Sci-Fi/Drama', 169, CURRENT_TIMESTAMP, 0);

-- SEATS for event-001 (The Dark Knight Rises) — 20 seats with per-seat pricing
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-01', 'A1', 'event-001', 'AVAILABLE', 450.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-02', 'A2', 'event-001', 'AVAILABLE', 450.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-03', 'A3', 'event-001', 'AVAILABLE', 450.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-04', 'A4', 'event-001', 'AVAILABLE', 450.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-05', 'A5', 'event-001', 'AVAILABLE', 450.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-06', 'B1', 'event-001', 'AVAILABLE', 350.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-07', 'B2', 'event-001', 'AVAILABLE', 350.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-08', 'B3', 'event-001', 'AVAILABLE', 350.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-09', 'B4', 'event-001', 'AVAILABLE', 350.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-10', 'B5', 'event-001', 'AVAILABLE', 350.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-11', 'C1', 'event-001', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-12', 'C2', 'event-001', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-13', 'C3', 'event-001', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-14', 'C4', 'event-001', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-15', 'C5', 'event-001', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-16', 'D1', 'event-001', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-17', 'D2', 'event-001', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-18', 'D3', 'event-001', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-19', 'D4', 'event-001', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e1-20', 'D5', 'event-001', 'AVAILABLE', 250.00, 0);

-- SEATS for event-002 (Inception) — 20 seats
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-01', 'A1', 'event-002', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-02', 'A2', 'event-002', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-03', 'A3', 'event-002', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-04', 'A4', 'event-002', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-05', 'A5', 'event-002', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-06', 'B1', 'event-002', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-07', 'B2', 'event-002', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-08', 'B3', 'event-002', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-09', 'B4', 'event-002', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-10', 'B5', 'event-002', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-11', 'C1', 'event-002', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-12', 'C2', 'event-002', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-13', 'C3', 'event-002', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-14', 'C4', 'event-002', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-15', 'C5', 'event-002', 'AVAILABLE', 250.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-16', 'D1', 'event-002', 'AVAILABLE', 200.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-17', 'D2', 'event-002', 'AVAILABLE', 200.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-18', 'D3', 'event-002', 'AVAILABLE', 200.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-19', 'D4', 'event-002', 'AVAILABLE', 200.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e2-20', 'D5', 'event-002', 'AVAILABLE', 200.00, 0);

-- SEATS for event-003 (Interstellar) — 15 seats
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-01', 'A1', 'event-003', 'AVAILABLE', 500.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-02', 'A2', 'event-003', 'AVAILABLE', 500.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-03', 'A3', 'event-003', 'AVAILABLE', 500.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-04', 'A4', 'event-003', 'AVAILABLE', 500.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-05', 'A5', 'event-003', 'AVAILABLE', 500.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-06', 'B1', 'event-003', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-07', 'B2', 'event-003', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-08', 'B3', 'event-003', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-09', 'B4', 'event-003', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-10', 'B5', 'event-003', 'AVAILABLE', 400.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-11', 'C1', 'event-003', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-12', 'C2', 'event-003', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-13', 'C3', 'event-003', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-14', 'C4', 'event-003', 'AVAILABLE', 300.00, 0);
INSERT INTO seats (id, seat_number, event_id, status, price, version) VALUES ('seat-e3-15', 'C5', 'event-003', 'AVAILABLE', 300.00, 0);
