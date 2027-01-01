package com.pocketpractice.holdem;

import android.content.*;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import java.util.*;
import com.pocketpractice.holdem.voice.R;

/** Main thread only. At most one live utterance and one current-state fallback. */
final class TableAudio {
    private final Context context;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final AudioManager manager;
    private final AudioAttributes attrs=new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
    private final AudioFocusRequest request;
    private final SharedPreferences prefs;
    private final int[] clips=new int[6];
    private final boolean[] loaded=new boolean[6];
    private SoundPool pool;
    private MediaPlayer music;
    private TextToSpeech tts;
    private boolean active,cup,focus,ready,closed,muted,starting,ducked;
    private int id,stream;
    private long until;
    private String waiting;
    private final Runnable chime=()->effect(Narrator.Fx.TURN);
    private final Runnable restore=()->{ducked=false;volume();};
    private final Runnable volumeCheck=new Runnable(){
        public void run(){
            if(!active||closed)return;
            boolean now=silent();
            if(now!=muted){
                muted=now;
                if(now)stop(); else update();
            }
            h.postDelayed(this,350);
        }
    };
    TableAudio(Context c,SharedPreferences p){
        context=c.getApplicationContext();prefs=p;
        manager=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
        request=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs).setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener(change->{
                if(!active||closed)return;
                focus=change==AudioManager.AUDIOFOCUS_GAIN;
                if(!focus)stop();else music();
            },h).build();
        try{
            pool=new SoundPool.Builder().setMaxStreams(2).setAudioAttributes(attrs).build();
            pool.setOnLoadCompleteListener((p0,s,status)->{
                for(int i=0;i<clips.length;i++)if(s==clips[i])loaded[i]=status==0;
            });
            int[] sounds={R.raw.cards,R.raw.chips,R.raw.muck,R.raw.knock,R.raw.turn,R.raw.award};
            for(int i=0;i<sounds.length;i++)clips[i]=pool.load(context,sounds[i],1);
        }catch(RuntimeException ignored){}
        initSpeech();
    }
    boolean on(String key){return prefs.getBoolean(key,true);}
    private boolean silent(){
        return manager==null||manager.isStreamMute(AudioManager.STREAM_MUSIC)||
            manager.getStreamVolume(AudioManager.STREAM_MUSIC)==0;
    }
    private boolean audible(){return active&&!closed&&focus&&!silent();}
    private void initSpeech(){
        if(closed||!on("voice")||starting||ready)return;
        starting=true;
        try{
            if(tts!=null)tts.shutdown();
            tts=new TextToSpeech(context,status->h.post(()->setup(status)));
        }catch(RuntimeException ex){starting=false;tts=null;}
    }
    static boolean local(Voice v){
        if(v==null||v.isNetworkConnectionRequired()||!"zh".equals(v.getLocale().getLanguage()))return false;
        String country=v.getLocale().getCountry();
        if(!country.isEmpty()&&!country.equals("CN")&&!country.equals("TW")&&!country.equals("SG"))return false;
        return v.getFeatures()==null||!v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
    }
    private void setup(int status){
        if(closed)return;
        starting=false;
        try{
            if(status!=TextToSpeech.SUCCESS||tts==null)return;
            Voice selected=null;
            for(Voice v:tts.getVoices()){
                if(!local(v))continue;
                if(selected==null||quality(v)>quality(selected))selected=v;
            }
            if(selected==null||tts.setVoice(selected)!=TextToSpeech.SUCCESS||!local(tts.getVoice()))return;
            tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            tts.setSpeechRate(1.13f);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                public void onStart(String token){}
                public void onDone(String token){h.post(()->finish(token,false));}
                public void onError(String token){h.post(()->finish(token,true));}
            });
            ready=true;
            if(waiting!=null&&audible()&&on("voice"))speak(waiting);
        }catch(RuntimeException ignored){ready=false;}
        finally{waiting=null;}
    }
    private int quality(Voice v){return v.getQuality()+("CN".equals(v.getLocale().getCountry())?1000:0);}
    String voiceState(){
        return !on("voice")?"已关闭":ready?"已启用 · 离线中文":starting?"正在检查离线语音":"暂无可用的离线中文语音，保留音效";
    }
    void toggle(String key){
        prefs.edit().putBoolean(key,!on(key)).apply();
        if(!on("voice"))cancel();
        if(!on("effects"))stopEffects();
        if(on("voice")&&key.equals("voice"))initSpeech();
        update();
    }
    void resume(boolean tournament){
        active=true;cup=tournament;muted=silent();
        update();h.removeCallbacks(volumeCheck);h.post(volumeCheck);
    }
    void pause(){
        active=false;h.removeCallbacks(volumeCheck);stop();abandon();
    }
    private void abandon(){
        if(manager!=null)manager.abandonAudioFocusRequest(request);
        focus=false;
    }
    private void update(){
        if(!active)return;
        if(silent()||!(on("effects")||on("voice")||(cup&&on("music")))){
            stop();abandon();return;
        }
        if(!focus)focus=manager.requestAudioFocus(request)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        music();
    }
    private void volume(){
        try{if(music!=null){float v=ducked?.053f:.195f;music.setVolume(v,v);}}catch(RuntimeException ignored){}
    }
    private void music(){
        try{
            if(!audible()||!cup||!on("music")){
                if(music!=null&&music.isPlaying())music.pause();
                return;
            }
            if(music==null){
                music=MediaPlayer.create(context,R.raw.lounge,attrs,0);
                if(music==null)return;
                music.setLooping(true);
            }
            volume();
            if(!music.isPlaying())music.start();
        }catch(RuntimeException ignored){}
    }
    private void effect(Narrator.Fx fx){
        if(fx==null||!on("effects")||!audible()||pool==null||!loaded[fx.ordinal()])return;
        float gain=fx==Narrator.Fx.TURN?.62f:.46f;
        stream=pool.play(clips[fx.ordinal()],gain,gain,1,0,1f);
    }
    private void stopEffects(){
        h.removeCallbacks(chime);
        if(pool!=null){if(stream!=0)pool.stop(stream);pool.autoPause();}
    }
    void cancel(){
        h.removeCallbacks(chime);h.removeCallbacks(restore);id++;waiting=null;until=0;
        try{if(tts!=null&&ready)tts.stop();}catch(RuntimeException ignored){}
        restore.run();
    }
    private void stop(){
        cancel();stopEffects();
        try{if(music!=null&&music.isPlaying())music.pause();}catch(RuntimeException ignored){}
    }
    private void finish(String token,boolean failed){
        if(!token.equals(String.valueOf(id))||closed)return;
        if(failed)ready=false;
        until=0;h.removeCallbacks(restore);restore.run();
    }
    private void speak(String text){
        if(!ready||!audible()||!on("voice"))return;
        String token=String.valueOf(++id);
        int ms=Math.min(5600,350+text.length()*175);
        try{
            if(!local(tts.getVoice())){finish(token,true);return;}
            ducked=true;volume();until=SystemClock.elapsedRealtime()+ms;
            h.removeCallbacks(restore);h.postDelayed(restore,ms+500);
            Bundle params=new Bundle();
            params.putString(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS,"true");
            if(tts.speak(text,TextToSpeech.QUEUE_FLUSH,params,token)!=TextToSpeech.SUCCESS)finish(token,true);
        }catch(RuntimeException ignored){finish(token,true);}
    }
    void cue(Narrator.Cue cue,boolean hero){
        if(cue==null)return;
        if(!audible()){cancel();return;}
        if(!cue.priority && until>SystemClock.elapsedRealtime()){
            effect(cue.fx);return;
        }
        cancel();
        effect(cue.fx);
        if(hero&&cue.fx!=Narrator.Fx.TURN){
            if(cue.fx==null)effect(Narrator.Fx.TURN);
            else h.postDelayed(chime,160);
        }
        if(cue.line.isEmpty()||!on("voice"))return;
        if(ready)speak(cue.line);
        else if(starting&&cue.priority)waiting=cue.line;
    }
    void destroy(){
        pause();closed=true;
        if(tts!=null)tts.shutdown();
        if(pool!=null)pool.release();
        if(music!=null)music.release();
        h.removeCallbacksAndMessages(null);
    }
}
