```

Use java
I'm creating a movie booking system. Where i need to implement the booking system on how the user will be able to book the tickets.

We will start with seat locking service

here are the requirements and the high level of what i want to build

you need to build only an MVP Day 0 application.


Assumptions:
Movie only for now.
We can use 3rd party payment services.
Assume small scale
Search >> Bookings
Users should be signed up
Modifications not needed for now.

—------------------------------------------------------------------------------
Requirements:
- I should be able to view the upcoming movies.
Search movies
Book the Movie (When starting booking we should hold the seat for the user for around X minutes in those X minutes no other user should be able to book those seats)
Payment success —> Create a ticket
Payment failure —> Holded seats should be available for other users
List all the tickets/bookings
Cancellation of bookings

—------------------------------------------------------------------------------
Core entities:
Event - (id, description, venueID, available_seats, date, type)
User - (id, name, contact)
Venue - (id, address, ….)
Ticket - (id, eventid, ….)
Booking - (id, userID, ticketID, status, paymentDetails)
Seat - (id, seatnumber, eventID, status)
audit - (Seat) [optional]

{
“Event_id_1,
}

{“user_id_1”}

{“ ”}


{“user_id_1”}, {seat_id1, seat_id2} -> {“Event_id_1, } ->



movie_name + date + time + venue_id→ unique for every row in events_table.

Select * from events
Where name = “asbs” and date_time = “asdsad” and venue_id = “xysz”

Seats
seatNumber + eventID -> unique for every row in seat_table.

—-------------------------------------------------------------------------

Request Flow - Booking 2 seats for movie1

/booking-service/movie1/seat_ids
Validate availability - Check available_seats in event, check user seats from seats db
Locking seat
Create multiple tickets for each seat
Create a booking record
Send response
{
	“Bookind id: avvs“
	Seats: []
	totalAmout:
	booking Expire:
}

Seat_staus -> AVAILABLE, LOCKED, RESERVED


Redis:
Seat_lock: {eventid}_{seatid} -> bookingid


DB:
update seats SET status = Locked
where id In (“xyz”, “abc”)  and status= “available”

```

```
Before jumping to the code can you tell me how are you planning to things how are you going to structure the code and also tell me the steps that you will do for the booking process.

Goal is to not deviate from @Cred/Requirements.txt. This is the approach we told in the interview and we now have to submit the working code for the approach.

So we can deviate little but not a lot so that we can justify our deviation also.

One more thing we can add more fields in our entities those were the important field which i wrote to explain things in the interview and didn't write other metadata/other descrptive coloumns.
```

```
looks good but some things i want you to follow

1. Controller → Service Interface → Service Impl → Repository. Every service should have an interface.

.2 use DTOs and Mapper classes.

3. Wrap all responses in a ApiResponse<T> with success, message, errorCode, data.

4. Centralized error handling Create an ErrorCode enum where each value has a code, a message, and an HTTP status. All exceptions flow through one GlobalExceptionHandler.

5. don't hardcode anything do not use magic strings/numvers.

6. create dummy data and add in sql table (users, venues, events, seats)
```

```
when we cancel a confirmed booking, the Redis locks from the earlier locked state are still active (they haven't expired yet). The code only releases Redis locks for locked status, not confirmed.

when Redis TTL expires, the DB lock is stale. Clean it up when another user tries to lock the same seat.

If the same user retries the booking for the same seats check if they already hold the lock handle client retries gracefully.
```

```
we can check if the locks are acquired by the user or not through the db right is the same user has placed the locks we should allow that
It was also present in requirements file that we validate the lock is even by the same user or not
```

```
Start the application and verify the flows once.
```

```
Can you update the readme file with correct curls?
```

```

{
  "success": true,
  "message": "Booking initiated. Complete payment before expiry.",
  "data": {
    "bookingId": "b7d689d0-fa79-4c3f-ae92-27e05f4a1e11",
    "bookingNumber": "BKG-20260214-00001",
    "userId": "user-001",
    "eventId": "event-001",
    "eventName": "The Dark Knight Rises",
    "venueName": "PVR Cinemas - Phoenix Mall",
    "seats": [
      { "seatId": "seat-e1-01", "seatNumber": "A1", "status": "AVAILABLE", "price": 450.0 },
      { "seatId": "seat-e1-02", "seatNumber": "A2", "status": "AVAILABLE", "price": 450.0 }
    ],
    "totalAmount": 900.0,
    "status": "LOCKED",
    "bookingExpiry": "2026-02-14T01:35:00",
    "paymentUrl": "https://mock-payment.example.com/pay/order_xyz123"
  }
}

Getting this response for Inititate booking curl

```

```
Why are we refetching from db again?
Isn't that a unnecessary call to db we do not want extra calls on db?
fetch once at the start, mutate in DB, update the in-memory objects, build response
```

```
Scheduler will then show the tickets unavailable for certain period of time even though they should be available instead since we have redis can we not set a ttl and once that ttl expires we can immediately show ticket as AVAILABLE?
```

```
now is the scheduler needed?
```

```
Do we need the db lock?
```

```
But since postgre has acid properties doesn't that handle maybe a bad user experience in case of redis down. But one write should complete before other can read right so will that handle it?
```

```
Can you check this flow again

1. I book
2. Wait for the defaultLockDurationSec
3. Check available seats - I should see the seats which were locked previously and has expired
4. If i again hit /api/bookings with the same data as in first step what should i get?
```

```
The expired bookings are still not shown as AVAILABLE
let's first dicuss what should happen and the steps
```

```
What happens if i get a lock then i restart my service and send the same req again?
```

```
the problem i'm facing is

1. i did lock seats
2. i restarted my service
3. now if i'm sending the same request with same userid

this is what i get
{
    "success": false,
    "message": "Failed to acquire seat locks. Seats may be held by another user.",
    "errorCode": "BOOKING-SEAT-UNAVAILABLE",
    "timestamp": "2026-02-14T02:50:25.865167"
}
```

```
No even if it locked in redis the same user should be able to get the boking?
Also note i dont want you to things hackily
```

```
in validateAllSeatsAvailable this we shoould instead check redis why are we checking db? why is redis there for?
```

```
Do we return if the booking has expired?

if (info.userId().equals(userId)) {
                // Same user holds the lock — client retry.
                // Try to return the existing booking if it still exists in DB.
                if (seat.getBookingId() != null) {
                    Optional<Booking> bookingOpt = bookingRepository.findById(seat.getBookingId());
                    if (bookingOpt.isPresent()) {
                        existingBooking = bookingOpt.get();
                    }
                }
                continue; // Same user — Lua script will overwrite if we proceed
            }

---
```

```
// ── Validate ticket limit per user ── not needed

```

```
Line 117 — H2 SELECT seats table. SUM(price) WHERE id IN.

do we need this db call
Since we have already fetched seats from db we can just get the price and then sum them


Also i thhink we are still complicating thigs
Like when we want to acquire locks we have 3 to 4 steps also when releasing should we consider putting them in a function?

instead of updating in memory at last this doesnt make sense here can we do update where the seats are being locked in db then in the update db call pass this updated in memory seat?
```

```
Extract Redis lock (via seatLockService) in seat lockService
```

```
checkSeatAvailability is this also a part of @Cred/movie-booking-system/src/main/java/com/moviebooking/service/SeatLockService.java ?

split: SeatLockService provides a per-seat lock status check, and BookingService interprets the results
```

```
Insted should we simplify and get the lock info only ?
```

```
@BookingService.java (145-160)
Now assume acquireLocks fail our in memory thing will return locked to the user ?
```

```
create a mock payment gateway implementation for now — this should be easily swappable with Razorpay/Stripe later.
```

```
How are we handling payment success but not able to boook
```

```
Let's write unit tests for booking service
before that can you give me all the possible scenarios?

like
initiateBooking: happy path, user/event not found, seats not for this event, seats already booked, same-user retry, Redis lock failure, DB lock row mismatch, payment order failure, stale DB locks, partial Redis failure with rollback

```

```
Empty seat list in request
Duplicate payment succes webhook (booking already CONFIRMED)
Payment failure for already expired booking
Seats don't belong to the requested event
2 users try tobook the very last available seat
```

```
Lets implement the test cases now
```

```
Now 2 things
1. We need to dockerize this application, possibly run a sql server in the docker also
2. Update readme as needed
```

```
add a health check route and it on read me i
```

```
why /actuator/health
```

```
    @Builder.Default
    private int maxTicketsPerUser = 10;

Remove this we do not need this
```

```
How can i do
1 Start the booking
2. Make payment failure

this is very big and hectic to just mark payment as pass or fail can we omit the hmac signature or make this simple like
if we want to pass or fail the payment for that booking we can pass some body parameters and do that
and in future if we want to add any payment our webhook can handle that

Maybe we can expose another end point which takes payment success true or false in body and then calls our Webhook?

Does that mimic the real payment gateway?

Also add a note in readme that we understand userid should be in headers but for convinence we are adding it in body for now
```

```
Can you change user name in sql from Rahul to Aaditya Kumar
Also add the tables in @Cred/movie-booking-system/README.md with their data

Add a note that we have pre added users,events for simplicity
```

```
add git ignore
```

```
In the readme file also tell how configurations are managed and can be altered for testing attach the file before the full flow
```
