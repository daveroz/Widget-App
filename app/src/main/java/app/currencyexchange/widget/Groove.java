package app.currencyexchange.widget;

import android.content.Context;
import android.media.session.MediaController;
import android.os.Handler;
import android.os.Looper;

/**
 * The app's ears while one of its pages is on screen (2.61), so the face on it nods along to what's playing. The Sound
 * widget's listening is the service's, and it stops while another app is in front, Worldly too; so each page listens
 * for itself, through Android's audio visualizer (the phone's own sound, never the microphone), once Sound levels is
 * allowed. When Worldly can see what's playing, only while something plays; otherwise whenever the page is on screen.
 */
final class Groove {
    private final Context ctx;
    private final SoundWave wave;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private boolean on;

    Groove(Context c) {
        ctx = c.getApplicationContext();
        wave = new SoundWave(ctx);
    }

    /** The beat of what's playing, for the faces. */
    Beat beat() {
        return wave.beat();
    }

    /** The page is on screen: listen while something plays. */
    void start() {
        on = true;
        ui.removeCallbacks(check);
        check.run();
    }

    /** The page has gone: stop listening, and forget the beat. */
    void stop() {
        on = false;
        ui.removeCallbacks(check);
        wave.stop();
    }

    /** Once a second: listening while something plays, not while nothing does. */
    private final Runnable check = new Runnable() {
        @Override public void run() {
            if (!on) return;
            if (wave.hasPermission() && playing()) {
                wave.start();
                wave.setPlaying(true);
            } else {
                wave.stop();
            }
            ui.postDelayed(this, 1000);
        }
    };

    private boolean playing() {
        if (!NowPlaying.hasAccess(ctx)) return true; // it can't tell: listen
        MediaController c = NowPlaying.controller(ctx);
        return c != null && NowPlaying.isPlaying(c);
    }
}
