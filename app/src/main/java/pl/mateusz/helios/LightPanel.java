package pl.mateusz.helios;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import org.json.JSONObject;
import java.util.*;

/**
 * Fork feature: the light panel behind a long press on a light tile, laid out to fit the 800 x 480 screen without a
 * scroll (WallPanel more-info style). Header: name, on/off, close. Body: vertical brightness and white temperature
 * sliders, quick colour buttons, and the light's own presets (effect_list). Each part shows only when LightControls
 * says the light supports it. Views only: every call goes through Host.send; a slider sends once, when the finger lifts.
 */
final class LightPanel {
    interface Host {
        EntityStates.Entity state();
        boolean live();
        /** Sends light.<service> with this data (may be null); null when it went out, else why it did not (nothing was sent). */
        String send(String service,JSONObject data);
    }
    private static final int WARM=0xFFFFB46B,COLD=0xFFD6E6FF;
    final Dialog dialog;
    private final Activity activity;
    private final Host host;
    private final Switch power;
    private final TextView brightnessLabel,temperatureLabel;
    private final VerticalSlider brightness,temperature;
    private final LinearLayout brightnessColumn,temperatureColumn,colorBlock,effectBlock,effectRow;
    private final View[] swatches=new View[LightControls.PRESET_HUES.length];
    private final List<Button> effectButtons=new ArrayList<>();
    private List<String> shownEffects=Collections.emptyList();
    /** Pixels per screen unit: the panel is laid out in the 800 x 480 units of the clock screen, whatever its density. */
    private final float unit;
    private boolean applying,usable;
    private LightControls controls;

    LightPanel(Activity a,String label,Host host){
        this.activity=a;this.host=host;
        android.util.DisplayMetrics m=a.getResources().getDisplayMetrics();
        unit=Math.min(Math.max(m.widthPixels,m.heightPixels)/800f,Math.min(m.widthPixels,m.heightPixels)/480f);
        dialog=new Dialog(a);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout column=Theme.dialogColumn(a,0);column.setPadding(px(16),px(12),px(16),px(12));column.setBackground(Theme.card(Theme.current().surface,px(Theme.RADIUS)));

        LinearLayout header=new LinearLayout(a);header.setOrientation(LinearLayout.HORIZONTAL);header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=text(Theme.label(a,label,0,false),22);title.setSingleLine(true);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        power=new Switch(a);power.setText(I18n.t("Włączone"));power.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(20));power.setTextColor(Theme.current().text);
        power.setThumbTintList(ColorStateList.valueOf(Theme.current().accent));power.setSwitchPadding(px(12));
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-2,px(56));pp.rightMargin=px(16);header.addView(power,pp);
        power.setOnCheckedChangeListener((b,on)->{if(!applying)send(on?"turn_on":"turn_off",null);});
        Button close=Theme.button(a,I18n.t("Zamknij"),false,px(17),px(Theme.RADIUS));close.setOnClickListener(v->dialog.cancel());
        header.addView(close,new LinearLayout.LayoutParams(px(128),px(56)));
        column.addView(header);

        LinearLayout body=new LinearLayout(a);body.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,px(316));bp.topMargin=px(12);column.addView(body,bp);
        brightnessLabel=text(Theme.label(a,"",0,true),16);brightness=new VerticalSlider(a);brightness.setMax(99);
        brightnessColumn=sliderColumn(a,body,brightness,brightnessLabel);
        temperatureLabel=text(Theme.label(a,"",0,true),16);temperature=new VerticalSlider(a);temperature.setGradient(WARM,COLD);
        temperatureColumn=sliderColumn(a,body,temperature,temperatureLabel);
        VerticalSlider.Listener sliders=new VerticalSlider.Listener(){
            public void onMove(VerticalSlider s,int v){if(controls!=null)labels(s==brightness?v+1:-2,s==temperature?controls.minKelvin+v:-2);}
            public void onRelease(VerticalSlider s,int v){
                if(applying||controls==null)return;
                if(s==brightness)send("turn_on",LightControls.brightnessData(v+1));
                else send("turn_on",controls.temperatureData(controls.minKelvin+v));
            }
        };
        brightness.setListener(sliders);temperature.setListener(sliders);

        LinearLayout right=new LinearLayout(a);right.setOrientation(LinearLayout.VERTICAL);
        body.addView(right,new LinearLayout.LayoutParams(0,-1,1));
        colorBlock=new LinearLayout(a);colorBlock.setOrientation(LinearLayout.VERTICAL);right.addView(colorBlock);
        colorBlock.addView(text(Theme.label(a,I18n.t("Kolor"),0,true),16));
        int per=LightControls.PRESET_HUES.length/2;
        for(int r=0;r<2;r++){
            LinearLayout row=new LinearLayout(a);row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,px(64));rp.topMargin=px(8);colorBlock.addView(row,rp);
            for(int n=r*per;n<(r+1)*per;n++){
                final int hue=LightControls.PRESET_HUES[n];
                View sw=new View(a);sw.setClickable(true);sw.setOnClickListener(v->{if(!applying&&usable)send("turn_on",LightControls.hueData(hue));});
                LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(0,-1,1);if(n<(r+1)*per-1)sp.rightMargin=px(8);
                row.addView(sw,sp);swatches[n]=sw;
            }
        }
        effectBlock=new LinearLayout(a);effectBlock.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,-2);ep.topMargin=px(16);right.addView(effectBlock,ep);
        effectBlock.addView(text(Theme.label(a,I18n.t("Efekty"),0,true),16));
        effectRow=new LinearLayout(a);effectRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams er=new LinearLayout.LayoutParams(-1,px(64));er.topMargin=px(8);effectBlock.addView(effectRow,er);

        // The window covers the whole screen: a tap on the free space around the panel closes it; the panel keeps its own taps.
        FrameLayout root=new FrameLayout(a);root.setOnClickListener(v->dialog.cancel());column.setClickable(true);
        root.addView(column,new FrameLayout.LayoutParams(px(760),-2,Gravity.CENTER));
        dialog.setContentView(root);dialog.setCanceledOnTouchOutside(true);
        if(dialog.getWindow()!=null)dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        refresh();
    }
    void show(){
        dialog.show();
        if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);
    }

    /** Re-reads the light; controls work only while HA is live and the light is known. */
    void refresh(){
        EntityStates.Entity e=host.state();
        controls=LightControls.of(e);
        usable=host.live()&&e!=null&&e.known();
        boolean on=e!=null&&"on".equals(e.state);
        applying=true;
        try{
            power.setChecked(on);power.setEnabled(usable);
            brightnessColumn.setVisibility(controls.brightness?View.VISIBLE:View.GONE);
            temperatureColumn.setVisibility(controls.temperature?View.VISIBLE:View.GONE);
            colorBlock.setVisibility(controls.color?View.VISIBLE:View.GONE);
            effectBlock.setVisibility(controls.effects.isEmpty()?View.GONE:View.VISIBLE);
            temperature.setMax(Math.max(1,controls.maxKelvin-controls.minKelvin));
            if(controls.brightnessPct>0)brightness.setValue(controls.brightnessPct-1);
            if(controls.kelvin>0)temperature.setValue(controls.kelvin-controls.minKelvin);
            brightness.setEnabled(usable);temperature.setEnabled(usable);
            labels(brightness.dragging()?-2:controls.brightnessPct,temperature.dragging()?-2:controls.kelvin);
            int picked=controls.presetIndex();
            for(int n=0;n<swatches.length;n++){
                int fill=Color.HSVToColor(new float[]{LightControls.PRESET_HUES[n],1f,1f});
                swatches[n].setBackground(n==picked?Theme.card(fill,Theme.current().text,px(4),px(14)):Theme.card(fill,px(14)));
                swatches[n].setEnabled(usable);swatches[n].setAlpha(usable?1f:.4f);
            }
            effects();
        }finally{applying=false;}
    }

    /** Rebuilds the preset buttons when the light's list changes; marks the active one. "off" reads as "no effect". */
    private void effects(){
        if(!controls.effects.equals(shownEffects)){
            shownEffects=controls.effects;effectRow.removeAllViews();effectButtons.clear();
            for(int n=0;n<shownEffects.size();n++){
                final String name=shownEffects.get(n);
                Button b=Theme.button(activity,"off".equalsIgnoreCase(name)?I18n.t("Bez efektu"):name,false,px(16),px(Theme.RADIUS));
                b.setSingleLine(true);
                b.setOnClickListener(v->{if(applying||!usable||controls==null)return;JSONObject d=controls.effectData(name);if(d!=null)send("turn_on",d);});
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(n<shownEffects.size()-1)lp.rightMargin=px(8);
                effectRow.addView(b,lp);effectButtons.add(b);
            }
        }
        Theme t=Theme.current();
        for(int n=0;n<effectButtons.size();n++){
            Button b=effectButtons.get(n);boolean active=controls.active(shownEffects.get(n));
            b.setBackground(Theme.card(active?t.accent:t.raised,px(Theme.RADIUS)));b.setTextColor(active?t.onColor(t.accent):t.text);
            b.setEnabled(usable);b.setAlpha(usable?1f:.4f);
        }
    }

    /** Slider captions; -1 shows a dash, -2 leaves the caption as it is (the finger owns it). */
    private void labels(int pct,int kelvin){
        if(pct!=-2)brightnessLabel.setText(I18n.t("Jasność: ").trim()+"\n"+(pct>0?pct+"%":"—"));
        if(kelvin!=-2)temperatureLabel.setText(I18n.t("Temperatura bieli: ").trim()+"\n"+(kelvin>0?kelvin+" K":"—"));
    }
    private LinearLayout sliderColumn(Activity a,LinearLayout body,VerticalSlider slider,TextView label){
        LinearLayout c=new LinearLayout(a);c.setOrientation(LinearLayout.VERTICAL);c.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(px(88),0,1);c.addView(slider,sp);
        label.setGravity(Gravity.CENTER);label.setMaxLines(3);c.addView(label,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(px(128),-1);cp.rightMargin=px(12);body.addView(c,cp);
        return c;
    }
    private int px(float units){return Math.round(units*unit);}
    private TextView text(TextView t,float units){t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,units*unit);return t;}
    private void send(String service,JSONObject data){
        String why=host.send(service,data);
        if(why!=null){Toast.makeText(dialog.getContext(),why,Toast.LENGTH_SHORT).show();refresh();}
    }
}
