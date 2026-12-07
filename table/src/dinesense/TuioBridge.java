package dinesense;

import TUIO.TuioBlob;
import TUIO.TuioCursor;
import TUIO.TuioListener;
import TUIO.TuioObject;
import TUIO.TuioTime;

/** Lab 1 TUIO listener: reacTIVision marker events -> TableState. Fingers and blobs are not used. */
public final class TuioBridge implements TuioListener {
    private final TableState state;
    private final Runnable repaint;
    private boolean announced;

    public TuioBridge(TableState state, Runnable repaint) {
        this.state = state;
        this.repaint = repaint;
    }

    @Override
    public void addTuioObject(TuioObject tobj) {
        state.placeCard(tobj.getSessionID(), tobj.getSymbolID(), tobj.getX(), tobj.getY(), tobj.getAngleDegrees());
        repaint.run();
    }

    @Override
    public void updateTuioObject(TuioObject tobj) {
        state.moveCard(tobj.getSessionID(), tobj.getX(), tobj.getY(), tobj.getAngleDegrees());
        repaint.run();
    }

    @Override
    public void removeTuioObject(TuioObject tobj) {
        state.liftCard(tobj.getSessionID());
        repaint.run();
    }

    @Override
    public void refresh(TuioTime frameTime) {
        state.tuioFrame();
        if (!announced) {
            announced = true;
            System.out.println("Receiving TUIO frames from reacTIVision");
        }
    }

    @Override
    public void addTuioCursor(TuioCursor tcur) {
    }

    @Override
    public void updateTuioCursor(TuioCursor tcur) {
    }

    @Override
    public void removeTuioCursor(TuioCursor tcur) {
    }

    @Override
    public void addTuioBlob(TuioBlob tblb) {
    }

    @Override
    public void updateTuioBlob(TuioBlob tblb) {
    }

    @Override
    public void removeTuioBlob(TuioBlob tblb) {
    }
}
