# NetBooksTCP

A lightweight, multithreaded Java client-server application that uses TCP sockets to manage a central book registry (bibliography database). It features a desktop Swing GUI for interacting with the database and safely processes concurrent client requests.

---

## 🚀 How It Works

### 1. Networking & Connection

* **Protocol:** Uses connection-oriented TCP to guarantee reliable transmission without losing data.
* **Server:** Runs continuously on a specified port (defaulting to `4000`), waiting for and accepting multiple client connections.
* **Client:** Connects via a desktop GUI using a loopback IP (`127.0.0.1`) and the designated server port.

### 2. Threading Pipeline

To keep the application fast and responsive, tasks are split into background threads:

* **Receiving Thread:** Both client and server run a reading loop that listens for incoming message bytes.
* **Sending Thread:** Uses a synchronized queue (`LinkedBlockingQueue`) to store outbound messages safely, preventing data collisions when multiple threads send data at once.

### 3. Request Format & Commands

Data is serialized into flat binary packets containing a **1-byte command** followed by the book details (`BibEntry` attributes):

* `0x00` (**SUBMIT**): Adds a new book to the database.
* `0x01` (**UPDATE**): Edits an existing book by its ISBN.
* `0x02` (**GET**): Searches for books matching specific fields.
* `0x03` (**REMOVE**): Deletes a book record from the system.
* `0x05` (**GETALL**): Retrieves every book stored on the server.

### 4. Safety & Error Handling

* **Data Security:** Core database methods (`addEntry`, `updateEntry`, `removeEntry`) are strictly `synchronized` to prevent multi-user data corruption.
* **Crash Prevention:** The client validates ISBN formats before sending data, and both sides gracefully trap unexpected disconnects (`EOFException`) to clean up open network sockets safely.
