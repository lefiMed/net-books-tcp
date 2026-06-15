import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.*;
import java.net.InetAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;

public class Client {

    //all commands masks
    public static final byte SUBMIT = 0x00;
    public static final byte UPDATE = 0x01;
    public static final byte GET = 0x02;
    public static final byte REMOVE = 0x03;
    public static final byte ShowResult = 0x04;
    public static final byte GETALL = 0x05;
    private static byte MSG = SUBMIT;
    //Client instance
    public static TcpClient client;

    // main entry point
    public static void main(String[] args) {
        final ClientGui clientGui = new ClientGui();
        client = new TcpClient("127.0.0.1", 4000, null);
        client.setListener(new TcpListener() {
            @Override
            public void onSend(byte[] bytes) {
                System.out.println("onSend" + new String(bytes));
            }

            @Override
            public void onRecive(byte[] bytes, InetAddress from) {
                System.out.println("client onRecive: ");
                System.out.println(new String(bytes));
                clientGui.showResult("");
                clientGui.showResult(new String(bytes));
            }

            @Override
            public void onConnect() {
                //client.send("hi server".getBytes());
                clientGui.connectButton.setEnabled(false);
                clientGui.disconnectButton.setEnabled(true);
                clientGui.sendButton.setEnabled(true);
            }

            @Override
            public void onDisconnect() {
                clientGui.connectButton.setEnabled(true);
                clientGui.disconnectButton.setEnabled(false);
                clientGui.sendButton.setEnabled(false);
            }
        });

        JFrame frame = new JFrame("ClientGui");
        frame.setContentPane(clientGui.panel);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setResizable(false);
        frame.setMinimumSize(new Dimension(500,600));
        frame.pack();
        frame.setVisible(true);
    }

    //Tcp client class
    static class TcpClient {
        protected String TAG = "TcpClient";

        protected int port;
        protected Thread mThread;
        protected boolean isDestroyed;
        private final static boolean isDebug = true;
        private Socket mSocket;
        private Thread mReciving;
        private SendingThread mSending;
        public TcpListener listener;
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

    //tcp listener for client soked side
    interface TcpListener {

        void onSend(byte[] bytes);

        void onRecive(byte[] bytes, InetAddress from);

        void onConnect();

        void onDisconnect();
    }

    //Gui elment constract and definition
    static class ClientGui{

        JPanel panel;
        JTextField isbnField;
        JTextField titleField;
        JTextField authorField;
        JTextField publisherField;
        JTextField yearField;
        JTextPane textPane;
        JButton connectButton;
        JButton disconnectButton;
        JButton sendButton;

        public ClientGui() {
            panel = new JPanel();
            panel.setLayout(null);
            panel.setBounds(0,0,500,600);
            JLabel ipLabel = new JLabel("Ip Adress");
            JLabel ipPort = new JLabel("Port");
            JTextField ipAdressFiled = new JTextField();
            JTextField portFiled = new JTextField();
            ipLabel.setBounds(20, 10, 60, 20);
            ipAdressFiled.setBounds(100,10,100,20);
            ipPort.setBounds(20, 40, 60, 20);
            portFiled.setBounds(100,40,100,20);
            ipAdressFiled.setText("127.0.0.1");
            portFiled.setText("4000");

            connectButton = new JButton("Connect");
            disconnectButton = new JButton("Diconnect");
            sendButton = new JButton("Send");
            connectButton.setBounds(320,10,100,20);
            disconnectButton.setBounds(320,40,100,20);
            sendButton.setBounds(320,80,100,20);
            connectButton.setEnabled(true);
            disconnectButton.setEnabled(false);
            sendButton.setEnabled(false);

            JRadioButton submitRadioButton = new JRadioButton("Submit",true);
            JRadioButton updateRadioButton = new JRadioButton("Update",false);
            JRadioButton getRadioButton = new JRadioButton("Get",false);
            JRadioButton removeRadioButton = new JRadioButton("Remove",false);
            submitRadioButton.setBounds(20, 80, 70, 20);
            updateRadioButton.setBounds(90, 80, 70, 20);
            getRadioButton.setBounds(160, 80, 60, 20);
            removeRadioButton.setBounds(220, 80, 80, 20);

            JCheckBox allBox = new JCheckBox("Get ALL");
            allBox.setBounds(160, 60, 80, 20);
            allBox.setEnabled(false);

            ButtonGroup group = new ButtonGroup();
            group.add(submitRadioButton);
            group.add(updateRadioButton);
            group.add(getRadioButton);
            group.add(removeRadioButton);

            isbnField = new JTextField();
            titleField = new JTextField();
            authorField = new JTextField();
            publisherField = new JTextField();
            yearField = new JTextField();
            JLabel isbnLabel = new JLabel("ISBN");
            JLabel titleLabel = new JLabel("Title");
            JLabel authorLabel = new JLabel("Auther");
            JLabel publisherLabel = new JLabel("Publisher");
            JLabel yearLabel = new JLabel("Year");
            isbnLabel.setBounds(20,120, 60,20);
            titleLabel.setBounds(20,150, 60,20);
            authorLabel.setBounds(20,180, 60,20);
            publisherLabel.setBounds(20,210, 60,20);
            yearLabel.setBounds(20,240, 60,20);
            isbnField.setBounds(100,120, 100,20);
            titleField.setBounds(100,150, 100,20);
            authorField.setBounds(100,180, 100,20);
            publisherField.setBounds(100,210, 100,20);
            yearField.setBounds(100,240, 100,20);
            isbnField.setText("9783161484100");
            titleField.setText("title");
            authorField.setText("author");
            publisherField.setText("publisher");
            yearField.setText("2006");

            JLabel resultLabel = new JLabel("Result");
            textPane = new JTextPane();
            resultLabel.setBounds(20,280, 60,20);
            textPane.setBounds(15,300, 455,250);

            panel.add(ipAdressFiled);
            panel.add(portFiled);
            panel.add(connectButton);
            panel.add(disconnectButton);
            panel.add(sendButton);
            panel.add(submitRadioButton);
            panel.add(updateRadioButton);
            panel.add(getRadioButton);
            panel.add(removeRadioButton);
            panel.add(isbnField);
            panel.add(titleField);
            panel.add(authorField);
            panel.add(publisherField);
            panel.add(yearField);
            panel.add(textPane);
            panel.add(ipLabel);
            panel.add(ipPort);
            panel.add(isbnLabel);
            panel.add(titleLabel);
            panel.add(authorLabel);
            panel.add(publisherLabel);
            panel.add(yearLabel);
            panel.add(resultLabel);
            panel.add(allBox);

            connectButton.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    String ip = ipAdressFiled.getText();
                    int port = Integer.parseInt(portFiled.getText());
                    client.setAddress(ip);
                    client.setPort(port);
                    client.start();
                }
            });
            disconnectButton.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    client.destroy();
                }
            });
            sendButton.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    showResult("");
                    if (MSG == SUBMIT) {
                        //add entry
                        BibEntry entry = getEntry();
                        if(validateIsbn13(isbnField.getText())) {
                            Query query = new Query(SUBMIT, entry);
                            client.send(queryToBuffer(query));
                            System.out.println("The ISBN is valid");
                        }else {
                            showResult("The ISBN not valid !!");
                            System.out.println("The ISBN is not valid !!");
                        }
                    } else if (MSG == UPDATE) {
                        //update entry
                        Query query = new Query(UPDATE, getEntry());
                        client.send(queryToBuffer(query));
                    } else if (MSG == GET) {
                        //return list
                        Query query = null;
                        if(allBox.isSelected()){
                            query = new Query(GETALL, getEntry());
                        }else{
                            query = new Query(GET, getEntry());
                        }
                        client.send(queryToBuffer(query));
                    } else if (MSG == REMOVE) {
                        //remove entry
                        Query query = new Query(REMOVE, getEntry());
                        client.send(queryToBuffer(query));
                    }
                }
            });
            submitRadioButton.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    allBox.setEnabled(false);
                    MSG = SUBMIT;
                }
            });
            updateRadioButton.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    allBox.setEnabled(false);
                    MSG = UPDATE;
                }
            });
            getRadioButton.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    allBox.setEnabled(true);
                    MSG = GET;
                }
            });
            removeRadioButton.addActionListener(new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    allBox.setEnabled(false);
                    MSG = REMOVE;
                }
            });
        }

        private BibEntry getEntry() {
            BibEntry entry = new BibEntry();
            if (!isbnField.getText().equals("")) {
                entry.setISBN(Long.parseLong(isbnField.getText()));
            }
            if (!titleField.getText().equals("")) {
                entry.setTitle(titleField.getText());
            }
            if (!authorField.getText().equals("")) {
                entry.setAuthor(authorField.getText());
            }
            if (!publisherField.getText().equals("")) {
                entry.setPublisher(publisherField.getText());
            }
            if (!yearField.getText().equals("")) {
                try {
                    entry.setYear(Integer.parseInt(yearField.getText()));
                }catch (Exception e){
                    entry.setYear(0);
                }

            }
            return entry;
        }

        // valude isbn 13
        public boolean validateIsbn13( String isbn ) {
            if ( isbn == null ) {
                return false;
            }

            //remove any hyphens
            isbn = isbn.replaceAll( "-", "" );

            //must be a 13 digit ISBN
            if ( isbn.length() != 13 ) {
                return false;
            }
            try {
                int tot = 0;
                for ( int i = 0; i < 12; i++ ) {
                    int digit = Integer.parseInt( isbn.substring( i, i + 1 ) );
                    tot += (i % 2 == 0) ? digit * 1 : digit * 3;
                }

                //checksum must be 0-9. If calculated as 10 then = 0
                int checksum = 10 - (tot % 10);
                if ( checksum == 10 ) {
                    checksum = 0;
                }

                return checksum == Integer.parseInt( isbn.substring( 12 ) );
            }
            catch ( NumberFormatException nfe )
            {
                //to catch invalid ISBNs that have non-numeric characters in them
                return false;
            }
        }
        // valude isbn 10
        private boolean isISBNValid(String theIsbn) {
            // length must be 10
            String isbn = new String(theIsbn);
            int n = isbn.length();
            if (n != 10 && n != 13)
                return false;

            if(n == 13)
                isbn = isbn.substring(3);
            // Computing weighted sum
            // of first 9 digits
            int sum = 0;
            for (int i = 0; i < 9; i++)
            {
                int digit = isbn.charAt(i) - '0';
                if (0 > digit || 9 < digit)
                    return false;
                sum += (digit * (10 - i));
            }

            // Checking last digit.
            char last = isbn.charAt(9);
            if (last != 'X' && (last < '0' ||
                    last > '9'))
                return false;

            // If last digit is 'X', add 10
            // to sum, else add its value
            sum += ((last == 'X') ? 10 : (last - '0'));

            // Return true if weighted sum
            // of digits is divisible by 11.
            return (sum % 11 == 0);
        }

        //print result to panle
        public void showResult(String msg) {
            textPane.setText(msg);
        }
    }
    // buffer the querry object then send it to server
    public static byte[] queryToBuffer(Query query){
        byte[] buff = null;
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        try {
            ObjectOutputStream objectOutputStream = new ObjectOutputStream(byteArrayOutputStream);
            objectOutputStream.writeByte(query.MSG);
            objectOutputStream.writeLong(query.entry.ISBN);
            objectOutputStream.writeObject(query.entry.Title);
            objectOutputStream.writeObject(query.entry.Author);
            objectOutputStream.writeObject(query.entry.Publisher);
            objectOutputStream.writeInt(query.entry.Year);
            objectOutputStream.flush();
            buff = byteArrayOutputStream.toByteArray();
            objectOutputStream.close();
            byteArrayOutputStream.close();

        } catch (IOException e) {
            e.printStackTrace();
        }
        return buff;
    }
}

// entry info class
class BibEntry{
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
class Query{
    public int MSG;
    public BibEntry entry;

    public Query(byte MSG, BibEntry entry) {
        this.MSG = MSG;
        this.entry = entry;
    }
}