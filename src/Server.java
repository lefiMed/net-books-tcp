import java.io.*;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.stream.Collectors;

public class Server {

    //all commands masks
    public static final byte SUBMIT = 0x00;
    public static final byte UPDATE = 0x01;
    public static final byte GET = 0x02;
    public static final byte REMOVE = 0x03;
    public static final byte ShowResult = 0x04;
    public static final byte GETALL = 0x05;

    //list contain bib. entry info
    public static List<BibEntry> bibliographyList;

    // main entry point
    public static void main(String[] args) {
        bibliographyList = new ArrayList<>();
        //inti server
        TcpServer tcpServer;
        if(args.length == 0){
            tcpServer = new TcpServer(4000, null);
        }else {
            tcpServer = new TcpServer(Integer.parseInt(args[0]), null);
        }
        //setserver listener
        tcpServer.setListener(new TcpListener() {
            @Override
            public void onSend(byte[] bytes) {
                System.out.println("tcpServer onSend: ");
                System.out.println(new String(bytes));
            }

            @Override
            public void onRecive(byte[] bytes, InetAddress from) {
                Query query = ((Query) objectfromBuffer(bytes));
                byte MSG = ((byte) query.MSG);
                if(MSG == SUBMIT){
                    //add entry
                    addEntry(query.entry);
                    System.out.println("recive Submit cmd from : "+from.toString());
                    showBibList();
                }else if(MSG == UPDATE){
                    //update entry
                    updateEntry(query.entry);
                    System.out.println("recive Update cmd from : "+from.toString());
                    showBibList();
                }else if(MSG == GET){
                    //return list
                    //updateEntry(query.entry);
                    String result = getEntrys(query.entry, false);
                    tcpServer.sendToClient(result.getBytes(), from);
                    System.out.println("recive Get cmd from : "+from.toString());
                    showBibList();
                    System.out.println("GETALL result: ");
                    System.out.println(result);
                }else if(MSG == REMOVE){
                    //remove entry
                    removeEntry(query.entry);
                    System.out.println("recive Remove cmd from : "+from.toString());
                    showBibList();
                }else if( MSG==GETALL){
                    String result = getEntrys(query.entry, true);
                    tcpServer.sendToClient(result.getBytes(), from);
                    System.out.println("recive GETALL cmd from : "+from.toString());
                    showBibList();
                    System.out.println("GETALL result: ");
                    System.out.println(result);
                }

            }

            @Override
            public void onConnect() {

            }

            @Override
            public void onDisconnect() {

            }
        });
        tcpServer.setServerListener(new Listener() {
            @Override
            public void started() {
                if(!bibliographyList.isEmpty())
                    bibliographyList.clear();
            }

            @Override
            public void finished() {
                if(!bibliographyList.isEmpty())
                    bibliographyList.clear();
            }
        });
        tcpServer.start();
    }
    //add new entry
    public synchronized static void addEntry(BibEntry entry){
        boolean add = true;
        for (BibEntry bibEntry : bibliographyList) {
            if(bibEntry.ISBN == entry.ISBN){
                add = false;
                break;
            }
        }
        if(add){
            bibliographyList.add(entry);
        }
    }
    //upate entry
    public synchronized static void updateEntry(BibEntry entry){
        for (int i = 0; i < bibliographyList.size(); i++) {
            if(bibliographyList.get(i).ISBN == entry.ISBN){
                if(!entry.Title.equals(""))
                    bibliographyList.get(i).setTitle(entry.Title);
                if(!entry.Author.equals(""))
                    bibliographyList.get(i).setAuthor(entry.Author);
                if(!entry.Publisher.equals(""))
                    bibliographyList.get(i).setPublisher(entry.Publisher);
                if(entry.Year!=0)
                    bibliographyList.get(i).setYear(entry.Year);
                break;
            }
        }
    }
    //remove entry
    public synchronized static void removeEntry(BibEntry entry){
        if(entry.ISBN != 0){
            for (int i = 0; i < bibliographyList.size(); i++) {
                if(bibliographyList.get(i).ISBN == entry.ISBN) {
                    bibliographyList.remove(i);
                    break;
                }
            }
        }else if(!entry.Title.equals("")){
            bibliographyList.removeIf(o -> ((BibEntry) o).Title.equals(entry.Title));
        }else if(!entry.Publisher.equals("")){
            bibliographyList.removeIf(o -> ((BibEntry) o).Publisher.equals(entry.Publisher));
        }else if(!entry.Author.equals("")){
            bibliographyList.removeIf(o -> ((BibEntry) o).Author.equals(entry.Author));
        }else if(entry.Year!=0){
            bibliographyList.removeIf(o -> ((BibEntry) o).Year == entry.Year);
        }
    }
    //get all entrys
    public static String getEntrys(BibEntry entry, boolean getall){
        List<BibEntry> rr = new ArrayList<>();
        rr.clear();
        String rslt = "";
        if(getall){
            rr = bibliographyList;
        }else {
            if (entry.ISBN != 0) {
                for (int i = 0; i < bibliographyList.size(); i++) {
                    if (bibliographyList.get(i).ISBN == entry.ISBN) {
                        rr.add(bibliographyList.get(i));
                        break;
                    }
                }
            } else if (!entry.Title.equals("")) {
                rr = bibliographyList.stream().filter(o -> ((BibEntry) o).Title.equals(entry.Title)).collect(Collectors.toList());
            } else if (!entry.Publisher.equals("")) {
                rr = bibliographyList.stream().filter(o -> ((BibEntry) o).Publisher.equals(entry.Publisher)).collect(Collectors.toList());
            } else if (!entry.Author.equals("")) {
                rr = bibliographyList.stream().filter(o -> ((BibEntry) o).Author.equals(entry.Author)).collect(Collectors.toList());
            } else if (entry.Year != 0) {
                rr = bibliographyList.stream().filter(o -> ((BibEntry) o).Year == entry.Year).collect(Collectors.toList());
            }
        }
        for (BibEntry bibEntry : rr) {
            rslt = rslt + bibEntry.toString();
            rslt = rslt +" \r\n ";
        }
        return rslt;
    }

    public static void showBibList(){
        System.out.println("bibliographyList : ");

        String rslt = "";
        for (BibEntry bibEntry : bibliographyList) {
            rslt = rslt + bibEntry.toString();
            rslt = rslt +" \r\n ";
        }
        System.out.println(rslt);
    }
    //server listener
    public interface Listener{
        void started();
        void finished();
    }
    //soket client listener
    public interface TcpListener {

        void onSend(byte[] bytes);

        void onRecive(byte[] bytes, InetAddress from);

        void onConnect();

        void onDisconnect();
    }
    //tcp server
    public static class TcpServer {
        protected String TAG = "TcpServer";
        protected int port;
        protected Thread mThread;
        public boolean isDestroyed;
        private final static boolean isDebug = true;

        private ServerSocket serverSocket;
        private List<TcpClient> clients;
        public TcpListener listener;
        private boolean isAccepting;
        private Listener serverListener;

        public TcpServer(int port, TcpListener listener) {
            this.port = port;
            this.listener = listener;
            clients = new ArrayList<>();
        }

        public void start(){
            isAccepting = true;
            isDestroyed = false;
            mThread = createThread();
            mThread.start();
        }

        public void destroy(){
            isAccepting = false;
            isDestroyed = true;
            if(mThread != null) {
                mThread.interrupt();
                mThread = null;
            }
            closeServerSocket();
            for (TcpClient client : clients) {
                client.destroy();
            }
        }

        protected Thread createThread() {
            return new Thread(new ServerThread());
        }

        private class ServerThread implements Runnable{
            @Override
            public void run() {
                try {
                    serverSocket = new ServerSocket(port);
                    if(serverListener!=null)
                        serverListener.started();
                    log("tcp server created");
                    while (isAccepting) {
                        log("tcp server wait for connection");
                        Socket acceptedSocket = serverSocket.accept();
                        acceptedSocket.setKeepAlive(true);
                        acceptedSocket.setSoTimeout(0);
                        acceptClient(acceptedSocket);
                        log("tcp server connecting ...");
                    }
                    log("tcp server end");
                } catch (IOException ex) {
                    ex.printStackTrace();
                }
            }
        }

        private void closeServerSocket(){
            if(serverSocket!=null && !serverSocket.isClosed()){
                try {
                    serverSocket.close();
                    if(serverListener!=null)
                        serverListener.finished();
                    log("close tcp socket server");
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }

        public void setServerListener(Listener serverListener) {
            this.serverListener = serverListener;
        }

        public void setListener(TcpListener listener) {
            this.listener = listener;
        }

        public void stopAccepting(){
            isAccepting = false;
        }

        private synchronized void acceptClient(Socket socket){
            clients.add(new TcpClient(socket, listener));
            log("inet "+socket.getInetAddress());
            log("port "+socket.getPort());

            log("local inet "+socket.getLocalAddress());
            log("local port "+socket.getLocalPort());
        }

        public void sendToAll(byte[] data) {
            //log("all  clients : "+clients.size());
            Iterator<TcpClient> iterator = clients.iterator();
            while (iterator.hasNext()){
                TcpClient client = iterator.next();
                if(client.getSocket().isClosed()){
                    client.destroy();
                    iterator.remove();
                }else {
                    client.send(data);
                }
            }
        }

        public void sendToAther(byte[] data , InetAddress addr){
            Iterator<TcpClient> iterator = clients.iterator();
            while (iterator.hasNext()){
                TcpClient client = iterator.next();
                if(client.getSocket().isClosed()){
                    client.destroy();
                    iterator.remove();
                }else if(!client.getSocket().getInetAddress().getHostAddress().equals(addr.getHostAddress())){
                    client.send(data);
                }
            }
        }

        public void sendToClient(byte[] data , InetAddress addr){
            Iterator<TcpClient> iterator = clients.iterator();
            while (iterator.hasNext()){
                TcpClient client = iterator.next();
                if(client.getSocket().isClosed()){
                    client.destroy();
                    iterator.remove();
                }else if(client.getSocket().getInetAddress().getHostAddress().equals(addr.getHostAddress())){
                    client.send(data);
                }
            }
        }

        public static void log(String log){
            //if(isDebug) Log.d(TAG, log);
            if(isDebug) System.out.println(log);
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }

    }
    //class of socket client server side
    static class TcpClient {

        protected String TAG = "TcpClient";
        protected int port;
        protected Thread mThread;
        protected boolean isDestroyed;
        private final static boolean isDebug = true;

        private Socket mSocket;
        private Thread mReciving;
        private SendingThread mSending;
        private TcpListener listener;
        private final String disconnect = "disConnect";
        private String address;

        public TcpClient(String address, int port, TcpListener listener) {
            this.port = port;
            this.listener = listener;
            this.address = address;
        }

        public TcpClient(Socket socket, TcpListener listener) {
            this.listener = listener;
            this.mSocket = socket;
            startConnection();
        }

        public void start() {
            isDestroyed = false;
            mThread = createThread();
            mThread.start();
        }

        public void destroy() {
            send(disconnect.getBytes());
            isDestroyed = true;
            if(mThread != null) {
                mThread.interrupt();
                mThread = null;
            }
            if (mSending != null)
                mSending.dispose();
            if (mReciving != null)
                mReciving.interrupt();
            closeSocket();
        }

        protected Thread createThread() {
            return new Thread(new ClientThread());
        }

        class ClientThread implements Runnable {
            @Override
            public void run() {
                try {
                    mSocket = new Socket(address, port);
                    mSocket.setKeepAlive(true);
                    mSocket.setSoTimeout(0);
                    //mSocket.setTcpNoDelay(false);
                    log("tcp client connecting to server");
                    startConnection();
                    log("tcp client end");
                } catch (IOException ex) {
                    ex.printStackTrace();
                }
            }
        }
        //reciving thread
        class RecivingThread implements Runnable {
            @Override
            public void run() {
                byte[] bytes = null;
                try {
                    while (!isDestroyed) {
                        log("tcp client wait for msg");
                        DataInputStream dIn = new DataInputStream(mSocket.getInputStream());
                        int length = dIn.readInt();
                        bytes = new byte[length];
                        if (length > 0) {
                            dIn.readFully(bytes, 0, bytes.length);
                        }
                        // onReceive(myLooper, listener, bytes, connectionSocket.getInetAddress());
                        updateState(bytes);
                        if (listener != null)
                            listener.onRecive(bytes, mSocket.getInetAddress());
                    }

                    log("end reciving");
                } catch (SocketTimeoutException ex) {
                    ex.printStackTrace();
                    closeSocket();
                } catch (EOFException ex) {
                    ex.printStackTrace();
                    closeSocket();
                } catch (IOException ex) {
                    ex.printStackTrace();
                }
            }

            private void updateState(byte[] buff) {
                String state = new String(buff);
                switch (state) {
                    case disconnect:
                        destroy();
                        log("disconnected");
                        if (listener != null)
                            listener.onDisconnect();
                        break;
                }
            }
        }
        //sending thread
        class SendingThread extends Thread {
            private BlockingQueue<SendObject> queue;

            SendingThread() {
                queue = new LinkedBlockingQueue<>(100);
            }

            @Override
            public void run() {
                while (!isDestroyed) {
                    try {
                        log("queue wait for take");
                        queue.take().run();
                    } catch (InterruptedException e) {
                        e.printStackTrace();
                    }
                }
            }

            void add(byte[] data) {
                if (!isDestroyed)
                    queue.add(new SendObject(data));
            }

            void dispose() {
                if (queue != null) {
                    queue.clear();
                    queue = null;
                }
                this.interrupt();
            }

            class SendObject implements Runnable {
                private byte[] data;

                SendObject(byte[] data) {
                    this.data = data;
                }

                @Override
                public void run() {
                    sendData(data);
                }
            }

            private synchronized void sendData(byte[] data) {
                try {
                    if (mSocket != null && !mSocket.isClosed()) {
                        DataOutputStream dOut = new DataOutputStream(mSocket.getOutputStream());
                        dOut.writeInt(data.length); // write length of the message
                        dOut.write(data);// write the message
                        if (listener != null)
                            listener.onSend(data);
                    } else {
                        log("tcp socket is null or is closed");
                    }
                } catch (IOException ex) {
                    ex.printStackTrace();
                }
            }
        }

        public void send(byte[] data) {
            if (mSending != null) {
                mSending.add(data);
            }
        }

        private void startConnection() {
            mReciving = new Thread(new RecivingThread());
            mReciving.start();
            mSending = new SendingThread();
            mSending.start();
            if (listener != null)
                listener.onConnect();
        }

        public Socket getSocket() {
            return mSocket;
        }

        public void closeSocket() {
            if (mSocket != null && !mSocket.isClosed()) {
                try {
                    if (listener != null)
                        listener.onDisconnect();
                    mSocket.close();
                    log("close socket");
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }

        public void setAddress(String address) {
            this.address = address;
        }

        public void setListener(TcpListener listener) {
            this.listener = listener;
        }

        public static void log(String log){
            //if(isDebug) Log.d(TAG, log);
            if(isDebug) System.out.println(log);
        }

        public int getPort() {
            return port;
        }

        public void setPort(int port) {
            this.port = port;
        }
    }
    
    // helper- methods

    public static byte[] objectToBuffer(Object object){
        byte[] buff = null;
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        try {
            ObjectOutputStream objectOutputStream = new ObjectOutputStream(byteArrayOutputStream);
            objectOutputStream.writeObject(object);
            buff = byteArrayOutputStream.toByteArray();
            objectOutputStream.close();
            byteArrayOutputStream.close();

        } catch (IOException e) {
            e.printStackTrace();
        }
        return buff;
    }

    public static Object objectfromBuffer(byte[] buff){
        Query query = new Query();
        ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(buff);
        try {
            ObjectInputStream objectInputStream = new ObjectInputStream(byteArrayInputStream);
            query.MSG = objectInputStream.readByte();
            query.entry.ISBN = objectInputStream.readLong();
            query.entry.Title = ((String) objectInputStream.readObject());
            query.entry.Author = ((String) objectInputStream.readObject());
            query.entry.Publisher = ((String) objectInputStream.readObject());
            query.entry.Year = objectInputStream.readInt();
            objectInputStream.close();
            byteArrayInputStream.close();

        } catch (IOException | ClassNotFoundException e) {
            e.printStackTrace();
        }
        return query;
    }

    // entry info class
    static class BibEntry{
        //  ISBN, TITLE, AUTHOR, PUBLISHER, YEAR.
        public long ISBN;
        public String Title;
        public String Author;
        public String Publisher;
        public int Year;

        public BibEntry() {
            Title = new String();
            Author = new String();
            Publisher = new String();
        }

        public BibEntry(long ISBN, String title, String author, String publisher, int year) {
            this.ISBN = ISBN;
            Title = title;
            Author = author;
            Publisher = publisher;
            Year = year;
        }

        public void setISBN(long ISBN) {
            this.ISBN = ISBN;
        }

        public void setTitle(String title) {
            Title = title;
        }

        public void setAuthor(String author) {
            Author = author;
        }

        public void setPublisher(String publisher) {
            Publisher = publisher;
        }

        public void setYear(int year) {
            Year = year;
        }

        @Override
        public String toString() {
            return "ISBN: "+this.ISBN+" Title: "+this.Title+" Author: "+this.Author+ " Publisher: "+this.Publisher+" Year: "+this.Year;
        }
    }
    // query ckass hav msg mske one byte and entry object
    static class Query{
        public int MSG;
        public BibEntry entry;

        public Query() {
            entry = new BibEntry();
        }

        public BibEntry getEntry() {
            return entry;
        }
    }

}