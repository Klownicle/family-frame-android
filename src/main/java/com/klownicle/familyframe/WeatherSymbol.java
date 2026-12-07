package com.klownicle.familyframe;
import android.content.Context;import android.graphics.*;import android.view.View;

/** Resolution-independent weather artwork, drawn locally rather than downloaded icons. */
final class WeatherSymbol extends View {
    private int code;private boolean day=true;private final Paint p=new Paint(3);
    WeatherSymbol(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void weather(int code,boolean day){if(this.code!=code||this.day!=day){this.code=code;this.day=day;invalidate();}}
    @Override protected void onDraw(Canvas c){super.onDraw(c);c.save();c.scale(getWidth()/64f,getHeight()/64f);p.setStrokeWidth(2.5f);p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);p.setColor(0xFFFFCE78);
        if(code<=2){if(day){c.drawCircle(25,24,11,p);for(int i=0;i<8;i++){double a=i*Math.PI/4;c.drawLine(25+(float)Math.cos(a)*16,24+(float)Math.sin(a)*16,25+(float)Math.cos(a)*20,24+(float)Math.sin(a)*20,p);}}else{Path moon=new Path();moon.addCircle(23,24,15,Path.Direction.CW);moon.addCircle(30,18,14,Path.Direction.CCW);p.setStyle(Paint.Style.FILL);c.drawPath(moon,p);}}
        if(code>0){p.setStyle(Paint.Style.FILL);p.setColor(0xFFCEE4EB);c.drawRoundRect(12,29,57,45,8,8,p);c.drawCircle(25,29,12,p);c.drawCircle(41,33,10,p);}
        p.setStyle(Paint.Style.STROKE);p.setColor(0xFF85D2F1);if(code>=51&&code<=67||code>=80&&code<=82){for(int i=0;i<3;i++)c.drawLine(22+i*12,50,18+i*12,57,p);}else if(code>=71&&code<=77||code==85||code==86){for(int i=0;i<3;i++){float x=19+i*14;c.drawLine(x-3,52,x+3,58,p);c.drawLine(x+3,52,x-3,58,p);}}else if(code>=95){p.setColor(0xFFFFCE78);Path bolt=new Path();bolt.moveTo(35,44);bolt.lineTo(27,54);bolt.lineTo(34,54);bolt.lineTo(29,63);c.drawPath(bolt,p);}else if(code==45||code==48){c.drawLine(12,51,54,51,p);c.drawLine(19,58,48,58,p);}c.restore();
    }
}
