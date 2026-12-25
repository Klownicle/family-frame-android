package com.klownicle.familyframe;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.ScaleGestureDetector;
import android.widget.*;

/** Owns at most two decoded photos, recycling outgoing bytes only after detachment. UI thread only. */
final class PhotoSurface extends FrameLayout {
    private ImageView front,back;
    private Bitmap current,retiring;
    private long transition;
    private boolean fill=true,alignTop;
    interface Gestures { boolean available(); boolean mayBegin(float x,float y); void navigate(int direction); void interacted(); }
    private Gestures gestures;
    private final PhotoGesture gesture=new PhotoGesture();
    private boolean touchOwned;
    private ScaleGestureDetector pinch;
    private PhotoZoom zoom;
    private boolean pinched,panned,verticalOnly;
    private float lastX,lastY,downX,downY;
    private int pendingSwipe;
    private boolean staticMode;
    void staticMode(boolean enabled) {
        if (staticMode != enabled) cancelGesture();
        staticMode = enabled;
    }
    private static void trace(String state){if(android.util.Log.isLoggable("FamilyFrameGesture",android.util.Log.DEBUG))android.util.Log.d("FamilyFrameGesture",state);}
    boolean interacting(){return touchOwned||pendingSwipe!=0;}
    void gestures(Gestures value){cancelGesture();gestures=value;}
    void cancelGesture(){if(touchOwned)trace("Gesture cancelled by lifecycle or display change.");if(gesture!=null)gesture.cancel();touchOwned=false;pendingSwipe=0;if(front!=null){front.animate().cancel();front.setTranslationX(0);}}
    private void returnSwipe(){pendingSwipe=0;front.animate().cancel();front.animate().translationX(0).setDuration(180).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();}
    @Override public boolean onTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            if(pendingSwipe!=0)return true;
            touchOwned=gestures!=null&&gestures.available()&&gestures.mayBegin(event.getX(),event.getY());
            trace(touchOwned?"Touch accepted.":"Touch unavailable or over controls.");
            if(!touchOwned)return false;
            pendingSwipe=0;finishTransition();front.setTranslationX(0);
            pinched=false;panned=false;downX=lastX=event.getX();downY=lastY=event.getY();pinch.onTouchEvent(event);
            gesture.begin(event.getX(),event.getY(),ViewConfiguration.get(getContext()).getScaledTouchSlop(),Math.max(FrameUi.dp(getContext(),72),getWidth()*.18f));return true;
        }
        if(!touchOwned)return false;
        if(gestures==null||!gestures.available()){trace("Photo became unavailable during gesture.");cancelGesture();touchOwned=false;return true;}
        pinch.onTouchEvent(event);
        if(action==MotionEvent.ACTION_POINTER_DOWN||action==MotionEvent.ACTION_POINTER_UP){pinched=true;gesture.cancel();front.setTranslationX(0);}
        else if(action==MotionEvent.ACTION_MOVE){
            if(zoom==null&&current!=null&&!pinched&&event.getPointerCount()==1&&PhotoZoom.verticalDrag(event.getX()-downX,event.getY()-downY,ViewConfiguration.get(getContext()).getScaledTouchSlop())){
                float[] values=new float[9];front.getImageMatrix().getValues(values);PhotoZoom candidate=new PhotoZoom(current.getWidth(),current.getHeight(),getWidth(),getHeight(),values[Matrix.MSCALE_X],values[Matrix.MTRANS_X],values[Matrix.MTRANS_Y]);if(candidate.canPanVertical()){zoom=candidate;verticalOnly=true;}
            }
            if(zoom!=null&&zoom.canPan()&&!pinched&&event.getPointerCount()==1){
                float slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if(panned||(!verticalOnly&&Math.hypot(event.getX()-downX,event.getY()-downY)>slop)||verticalOnly&&PhotoZoom.verticalDrag(event.getX()-downX,event.getY()-downY,slop)){panned=true;gesture.cancel();zoom.pan(verticalOnly?0:event.getX()-lastX,event.getY()-lastY);applyZoom();}
            }
            lastX=event.getX();lastY=event.getY();
            for(int i=0;i<event.getHistorySize();i++)gesture.move(event.getHistoricalX(i),event.getHistoricalY(i),event.getPointerCount());gesture.move(event.getX(),event.getY(),event.getPointerCount());
            if(!staticMode&&!pinched&&!panned)front.setTranslationX(Math.max(-getWidth(),Math.min(getWidth(),gesture.offset(event.getX(),event.getY(),event.getPointerCount()))));
        }
        else if(action==MotionEvent.ACTION_UP){
            PhotoGesture.Action result=gesture.end(event.getX(),event.getY(),event.getPointerCount());touchOwned=false;
            trace("Release: "+result+", pinch="+pinched+", pan="+panned+", shifted="+(front.getTranslationX()!=0));
            if(pinched||panned){returnSwipe();gestures.interacted();}
            else if(result==PhotoGesture.Action.TAP)performClick();
            else if(!staticMode&&(result==PhotoGesture.Action.NEXT||result==PhotoGesture.Action.PREVIOUS)){pendingSwipe=result==PhotoGesture.Action.NEXT?1:-1;final int direction=pendingSwipe;gestures.navigate(direction);postDelayed(()->{if(pendingSwipe==direction&&!touchOwned)returnSwipe();},2000);}
            else {returnSwipe();gestures.interacted();}
        }else if(action==MotionEvent.ACTION_CANCEL){gesture.cancel();touchOwned=false;returnSwipe();}
        return true;
    }
    @Override public boolean performClick(){if(gestures==null||!gestures.available())return false;return super.performClick();}
    private final PhotoCountdown countdown=new PhotoCountdown();
    private final Paint countdownPaint=new Paint();
    private boolean countdownVisible,frameScheduled;
    private final Runnable countdownFrame=new Runnable(){public void run(){frameScheduled=false;if(countdownVisible&&isShown())invalidateCountdown();scheduleCountdown();}};
    PhotoSurface(Context context){super(context);back=image();front=image();addView(back,new LayoutParams(-1,-1));addView(front,new LayoutParams(-1,-1));setClickable(true);
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScaleBegin(ScaleGestureDetector detector){
                if(!touchOwned||current==null||getWidth()<=0||getHeight()<=0)return false;finishTransition();gesture.cancel();pinched=true;verticalOnly=false;
                if(zoom==null){float[] values=new float[9];front.getImageMatrix().getValues(values);zoom=new PhotoZoom(current.getWidth(),current.getHeight(),getWidth(),getHeight(),values[Matrix.MSCALE_X],values[Matrix.MTRANS_X],values[Matrix.MTRANS_Y]);}return true;
            }
            @Override public boolean onScale(ScaleGestureDetector detector){if(zoom==null)return false;zoom.zoom(detector.getScaleFactor(),detector.getFocusX(),detector.getFocusY());applyZoom();return true;}
        });
        pinch.setQuickScaleEnabled(false);pinch.setStylusScaleEnabled(false);
    }
    private void applyZoom(){if(zoom==null)return;Matrix matrix=new Matrix();matrix.setScale(zoom.scale,zoom.scale);matrix.postTranslate(zoom.x,zoom.y);front.setImageMatrix(matrix);}
    private ImageView image(){ImageView view=new ImageView(getContext());view.setScaleType(ImageView.ScaleType.MATRIX);return view;}
    void fill(boolean value){if(fill!=value)zoom=null;fill=value;transform(front);transform(back);}
    void alignment(String value){boolean top="top".equals(value);if(alignTop==top)return;alignTop=top;zoom=null;transform(front);transform(back);}
    void countdownVisible(boolean visible){if(countdownVisible==visible){scheduleCountdown();return;}countdownVisible=visible;stopCountdown();invalidateCountdown();scheduleCountdown();}
    void pauseCountdown(){countdown.pause(SystemClock.elapsedRealtime());stopCountdown();invalidateCountdown();}
    void resetCountdown(long deadline,boolean paused){countdown.resetDeadline(SystemClock.elapsedRealtime(),deadline,paused);invalidateCountdown();scheduleCountdown();}
    private boolean canAnimateCountdown(){return countdownVisible&&current!=null&&isAttachedToWindow()&&isShown()&&getWindowVisibility()==View.VISIBLE&&countdown.animating(SystemClock.elapsedRealtime());}
    private void scheduleCountdown(){if(!frameScheduled&&canAnimateCountdown()){frameScheduled=true;postDelayed(countdownFrame,33);}}
    private void stopCountdown(){if(countdownFrame!=null)removeCallbacks(countdownFrame);frameScheduled=false;}
    private void invalidateCountdown(){invalidate(0,Math.max(0,getHeight()-FrameUi.dp(getContext(),3)),getWidth(),getHeight());}
    @Override protected void dispatchDraw(Canvas canvas){super.dispatchDraw(canvas);if(countdownVisible&&current!=null&&countdown.hasPhoto()){
        float remaining=countdown.fraction(SystemClock.elapsedRealtime());if(remaining<=0)return;
        float top=getHeight()-FrameUi.dp(getContext(),2);countdownPaint.setColor(0x60000000);canvas.drawRect(0,top-1,getWidth(),getHeight(),countdownPaint);
        countdownPaint.setColor(0xD9ABDDCD);canvas.drawRect(getWidth()*(1-remaining),top,getWidth(),getHeight(),countdownPaint);
    }}
    @Override protected void onVisibilityChanged(View changed,int visibility){super.onVisibilityChanged(changed,visibility);cancelGesture();stopCountdown();if(countdown!=null)scheduleCountdown();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);cancelGesture();stopCountdown();if(countdown!=null)scheduleCountdown();}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();scheduleCountdown();}
    @Override protected void onDetachedFromWindow(){cancelGesture();touchOwned=false;stopCountdown();super.onDetachedFromWindow();}
    Bitmap thumbnail(){if(current==null||current.isRecycled())return null;float scale=Math.min(1f,256f/Math.max(current.getWidth(),current.getHeight()));Bitmap small=Bitmap.createScaledBitmap(current,Math.max(1,Math.round(current.getWidth()*scale)),Math.max(1,Math.round(current.getHeight()*scale)),true);return small==current?current.copy(Bitmap.Config.RGB_565,false):small;}
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){super.onLayout(changed,left,top,right,bottom);if(changed)zoom=null;transform(front);transform(back);}
    private void transform(ImageView view){
        if(view==front&&zoom!=null){applyZoom();return;}
        Drawable image=view.getDrawable();Matrix matrix=new Matrix();
        if(image!=null){
            PhotoTransform placement=PhotoTransform.calculate(image.getIntrinsicWidth(),image.getIntrinsicHeight(),
                view.getWidth()-view.getPaddingLeft()-view.getPaddingRight(),view.getHeight()-view.getPaddingTop()-view.getPaddingBottom(),fill,view.getTag() instanceof FocusRegion?(FocusRegion)view.getTag():null,alignTop);
            if(placement.valid){matrix.setScale(placement.scale,placement.scale);matrix.postTranslate(placement.x,placement.y);}
        }
        view.setImageMatrix(matrix);
    }
    void show(Bitmap bitmap,FocusRegion focus,boolean fade,long deadline,boolean paused){
        int swipe=pendingSwipe;float offset=front.getTranslationX();cancelGesture();touchOwned=false;zoom=null;finishTransition();Bitmap old=current;ImageView oldFront=front;front=back;back=oldFront;front.bringToFront();front.setImageBitmap(bitmap);front.setTag(focus);current=bitmap;retiring=old;
        countdown.rendered(SystemClock.elapsedRealtime(),deadline,paused);invalidateCountdown();scheduleCountdown();
        transform(front);transform(back);
        if(old==null||!fade&&swipe==0){front.setAlpha(1f);finishTransition();return;}
        if(swipe!=0){front.setAlpha(1f);front.setTranslationX(offset+(swipe>0?getWidth():-getWidth()));back.setTranslationX(offset);final long token=++transition;back.animate().translationX(swipe>0?-getWidth():getWidth()).setDuration(230).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();front.animate().translationX(0).setDuration(230).setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(()->{if(token==transition)finishTransition();}).start();return;}
        front.setAlpha(0f);final long token=++transition;
        front.animate().alpha(1f).setDuration(320).withEndAction(()->{if(token==transition)finishTransition();}).start();
    }
    void finishTransition(){transition++;front.animate().cancel();back.animate().cancel();if(!touchOwned&&pendingSwipe==0)front.setTranslationX(0);back.setTranslationX(0);front.setAlpha(1f);back.setImageDrawable(null);back.setTag(null);if(retiring!=null){retiring.recycle();retiring=null;}}
    void clear(){cancelGesture();touchOwned=false;zoom=null;stopCountdown();countdown.clear();finishTransition();front.setImageDrawable(null);front.setTag(null);if(current!=null){current.recycle();current=null;}invalidateCountdown();}
}
