package com.klownicle.familyframe;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;

/** Small native UI primitives shared by the fixed settings pages and photo controls. */
final class FrameUi {
    static final int BG=Color.rgb(16,23,25),RAIL=Color.rgb(23,32,34),CARD=Color.rgb(31,43,45),TEXT=Color.rgb(239,245,242),MUTED=Color.rgb(164,185,182),ACCENT=Color.rgb(171,221,205);
    static int dp(Context c,int n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
    static GradientDrawable rounded(Context c,int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));return d;}
    static Drawable touchBackground(Context c,int color,int radius,boolean light){
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},rounded(c,color,radius));
        states.addState(new int[]{android.R.attr.state_pressed},rounded(c,light?0xFF72B7A2:0xFF416963,radius));
        states.addState(new int[]{android.R.attr.state_focused},rounded(c,light?0xFF8BCAB5:0xFF34524D,radius));
        states.addState(new int[]{},rounded(c,color,radius));
        return new RippleDrawable(ColorStateList.valueOf(light?0x40606060:0x70ABDCCD),states,rounded(c,Color.WHITE,radius));
    }
    static TextView text(Context c,String value,int size,int color){TextView t=new TextView(c);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setFontFeatureSettings("kern");return t;}
    static Button button(Context c,String value,Runnable action){
        Button b=new Button(c);b.setText(value);b.setTextSize(17);b.setAllCaps(false);b.setTextColor(BG);b.setMinHeight(dp(c,52));
        b.setBackground(touchBackground(c,ACCENT,12,true));b.setPadding(dp(c,18),dp(c,8),dp(c,18),dp(c,8));b.setOnClickListener(v->action.run());return b;
    }
    static LinearLayout column(Context c){LinearLayout b=new LinearLayout(c);b.setOrientation(LinearLayout.VERTICAL);return b;}
    static LinearLayout card(Context c){LinearLayout b=column(c);b.setPadding(dp(c,24),dp(c,20),dp(c,24),dp(c,20));b.setBackground(rounded(c,CARD,20));return b;}
    static void switchStyle(Switch toggle){toggle.setTextColor(TEXT);toggle.setTextSize(18);toggle.setMinHeight(dp(toggle.getContext(),52));toggle.setButtonTintList(ColorStateList.valueOf(ACCENT));toggle.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{ACCENT,MUTED}));toggle.setTrackTintList(ColorStateList.valueOf(0xFF506864));}
    static final class IconButton extends ImageButton {
        private String symbol;
        IconButton(Context c,String symbol,String description,Runnable action){super(c);this.symbol=symbol;setContentDescription(description);setScaleType(ScaleType.CENTER);setMinimumWidth(dp(c,64));setMinimumHeight(dp(c,64));setBackground(touchBackground(c,Color.TRANSPARENT,16,false));setOnClickListener(v->action.run());}
        void symbol(String value,String description){symbol=value;setContentDescription(description);invalidate();}
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);canvas.save();canvas.translate(getWidth()/2f,getHeight()/2f);float scale=dp(getContext(),32)/32f;canvas.scale(scale,scale);
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(TEXT);p.setStrokeWidth(2.5f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);
            if("previous".equals(symbol)||"next".equals(symbol)){
                if("previous".equals(symbol))canvas.scale(-1,1);
                Path path=new Path();path.moveTo(-7,-10);path.lineTo(4,0);path.lineTo(-7,10);canvas.drawPath(path,p);canvas.drawLine(10,-10,10,10,p);
            }else if("pause".equals(symbol)){canvas.drawLine(-5,-10,-5,10,p);canvas.drawLine(5,-10,5,10,p);}
            else if("play".equals(symbol)){Path path=new Path();path.moveTo(-7,-11);path.lineTo(10,0);path.lineTo(-7,11);path.close();canvas.drawPath(path,p);}
            else if("hide".equals(symbol)){p.setColor(0xFFFF7775);canvas.drawLine(-9,-9,9,9,p);canvas.drawLine(9,-9,-9,9,p);}
            else{canvas.drawCircle(0,0,9,p);canvas.drawCircle(0,0,3,p);for(int i=0;i<8;i++){canvas.save();canvas.rotate(i*45);canvas.drawLine(0,-10,0,-14,p);canvas.restore();}}
            canvas.restore();
        }
    }
}
