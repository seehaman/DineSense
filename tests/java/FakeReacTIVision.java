import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** Sends TUIO 1.1 /tuio/2Dobj bundles over UDP exactly like reacTIVision, so tests need no camera. */
public final class FakeReacTIVision implements AutoCloseable {
    private final DatagramSocket socket = new DatagramSocket();
    private final InetAddress host = InetAddress.getLoopbackAddress();
    private final int port;
    private final Map<Integer, float[]> objects = new LinkedHashMap<>(); // session -> {marker, x, y, angleRad}
    private int frame = 1;

    public FakeReacTIVision(int port) throws IOException {
        this.port = port;
    }

    public void put(int session, int marker, float x, float y, float angleRad) throws IOException {
        objects.put(session, new float[] {marker, x, y, angleRad});
        send();
    }

    public void lift(int session) throws IOException {
        objects.remove(session);
        send();
    }

    /** One frame: alive list, one set per object, fseq. */
    public void send() throws IOException {
        ByteArrayOutputStream bundle = new ByteArrayOutputStream();
        bundle.write(pad("#bundle"));
        bundle.write(ByteBuffer.allocate(8).putLong(1).array());
        Object[] alive = new Object[objects.size() + 1];
        alive[0] = "alive";
        int i = 1;
        for (int session : objects.keySet()) {
            alive[i++] = session;
        }
        element(bundle, message(alive));
        for (Map.Entry<Integer, float[]> e : objects.entrySet()) {
            float[] o = e.getValue();
            element(bundle, message(new Object[] {"set", e.getKey(), (int) o[0], o[1], o[2], o[3],
                0f, 0f, 0f, 0f, 0f}));
        }
        element(bundle, message(new Object[] {"fseq", frame++}));
        byte[] data = bundle.toByteArray();
        socket.send(new DatagramPacket(data, data.length, host, port));
    }

    private static void element(ByteArrayOutputStream bundle, byte[] message) throws IOException {
        bundle.write(ByteBuffer.allocate(4).putInt(message.length).array());
        bundle.write(message);
    }

    private static byte[] message(Object[] args) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(pad("/tuio/2Dobj"));
        StringBuilder types = new StringBuilder(",");
        for (Object a : args) {
            types.append(a instanceof String ? 's' : a instanceof Integer ? 'i' : 'f');
        }
        out.write(pad(types.toString()));
        for (Object a : args) {
            if (a instanceof String) {
                out.write(pad((String) a));
            } else if (a instanceof Integer) {
                out.write(ByteBuffer.allocate(4).putInt((Integer) a).array());
            } else {
                out.write(ByteBuffer.allocate(4).putFloat((Float) a).array());
            }
        }
        return out.toByteArray();
    }

    private static byte[] pad(String text) {
        byte[] raw = text.getBytes(StandardCharsets.US_ASCII);
        byte[] padded = new byte[(raw.length / 4 + 1) * 4];
        System.arraycopy(raw, 0, padded, 0, raw.length);
        return padded;
    }

    @Override
    public void close() {
        socket.close();
    }
}
