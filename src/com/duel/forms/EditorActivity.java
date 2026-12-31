package com.duel.forms;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import android.util.AtomicFile;
import java.io.*;
import java.net.*;
import java.text.NumberFormat;
import java.util.Locale;
import org.json.*;

public class EditorActivity extends Activity {
    private static final int INK = 0xff162e38, TEAL = 0xff006b63, PAPER = 0xfff5f7f4;
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String REPO = "Xinramen/duel-shipping-forms";
    private static final int SAVE = 2;
    private LinearLayout page;
    private EditText notify, quantity;
    private TextView summary, status, updateStatus;
    private Button save;
    private TaiwanForm form;
    private AtomicFile original;
    private boolean checking, showCheckResult;
    private String pendingTag, pendingDigest;
    private static final int INSTALL_PERMISSION=3;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        original = new AtomicFile(new File(getFilesDir(),"taiwan.xlsx"));
        getWindow().setStatusBarColor(INK);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(PAPER);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(22),dp(26),dp(22),dp(30));
        scroll.addView(page);
        setContentView(scroll);
        label("SHIPPING FORMS",13,TEAL,true);
        label(TaiwanForm.TITLE,32,INK,true);
        label("Commercial invoice & packing list",16,INK,false);
        gap(18);
        status = label("",14,INK,false);
        gap(22);
        label("3. Notify party",17,INK,true);
        notify = field("Company, address and contact details");
        notify.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        notify.setMinLines(4);
        notify.setGravity(Gravity.TOP);
        label("Use up to six lines, in the order they should print.",13,INK,false);
        gap(16);
        label("14. Quantity",17,INK,true);
        quantity = field("1");
        quantity.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        quantity.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a) {}
            public void onTextChanged(CharSequence s,int st,int before,int count) { refresh(); }
            public void afterTextChanged(Editable e) {}
        });
        gap(16);
        summary = label("",16,INK,false);
        summary.setBackground(box(0xffe2efea)); summary.setPadding(dp(16),dp(12),dp(16),dp(12));
        gap(14);
        save = button("Export Excel file",true,v -> beginExport());
        gap(14);
        button("Check for updates",false,v -> checkUpdate(true));
        String version = version();
        updateStatus = label("Installed version " + version,14,INK,false);
        try {
            if (java.util.Arrays.asList(getAssets().list("")).contains("taiwan.xlsx")) {
                try (InputStream in = getAssets().open("taiwan.xlsx")) {
                    loadAndStore(in);
                }
            } else {
                try (InputStream in = original.openRead()) {
                    setForm(new TaiwanForm(in));
                } catch (Exception unavailable) {
                    try (InputStream in = getAssets().open("default-taiwan.xlsx")) {
                        setForm(new TaiwanForm(in));
                    }
                }
            }
        } catch (Exception e) { status.setText("Unable to load the Taiwan layout."); }
        if (state != null && form != null) {
            pendingTag=state.getString("pendingTag");
            pendingDigest=state.getString("pendingDigest");
            notify.setText(state.getString("party",notify.getText().toString()));
            quantity.setText(state.getString("qty",quantity.getText().toString()));
        }
        refresh();
        page.setFocusableInTouchMode(true); page.requestFocus();
        if(pendingTag==null) checkUpdate(false);
    }
    @Override public void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out); out.putString("party",notify.getText().toString());
        out.putString("qty",quantity.getText().toString());
        out.putString("pendingTag",pendingTag);
        out.putString("pendingDigest",pendingDigest);
    }
    private int dp(int n) { return Math.round(getResources().getDisplayMetrics().density*n); }
    private GradientDrawable box(int color) {
        GradientDrawable shape=new GradientDrawable(); shape.setColor(color); shape.setCornerRadius(dp(9)); return shape;
    }
    private void gap(int n) { page.addView(new View(this),1,dp(n)); }
    private TextView label(String text,int size,int color,boolean bold) {
        TextView v=new TextView(this); v.setText(text); v.setTextSize(size); v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        v.setPadding(0,dp(3),0,dp(3)); page.addView(v); return v;
    }
    private EditText field(String hint) {
        EditText v=new EditText(this); v.setHint(hint); v.setTextSize(16); v.setTextColor(INK);
        v.setBackground(box(0xffffffff)); v.setPadding(dp(12),dp(10),dp(12),dp(10));
        page.addView(v); return v;
    }
    private Button button(String title,boolean primary,View.OnClickListener listener) {
        Button v=new Button(this); v.setText(title); v.setAllCaps(false);
        v.setBackground(box(primary?TEAL:0xffe3e9e6)); v.setTextColor(primary?-1:INK);
        v.setOnClickListener(listener); page.addView(v); return v;
    }
    private void setForm(TaiwanForm loaded) {
        form=loaded;
        String[] lines=new String[6]; for(int i=0;i<6;i++) lines[i]=form.value("B"+(16+i));
        notify.setText(String.join("\n",lines).replaceFirst("\\n+$",""));
        quantity.setText(form.value("E26")); status.setText("Taiwan template ready");
    }
    private void loadAndStore(InputStream in) throws Exception {
        byte[] bytes = read(in,8*1024*1024);
        TaiwanForm next = new TaiwanForm(new ByteArrayInputStream(bytes));
        FileOutputStream out = original.startWrite();
        try { out.write(bytes); original.finishWrite(out); }
        catch (Exception e) { original.failWrite(out); throw e; }
        setForm(next);
    }
    private int units() {
        try { return Integer.parseInt(quantity.getText().toString()); }
        catch(NumberFormatException e) { return 0; }
    }
    private void refresh() {
        if(save==null) return;
        int q=units(); NumberFormat n=NumberFormat.getIntegerInstance(Locale.US);
        summary.setText("15. Unit price     $" + TaiwanForm.PRICE + "\n16. Amount        " +
            (q>0?"$"+n.format((long)q*TaiwanForm.PRICE):"—") + "\n17. Net weight     " +
            (q>0?n.format((long)q*TaiwanForm.NET)+" kg":"—") + "\n18. Gross weight  " +
            (q>0?n.format((long)q*TaiwanForm.GROSS)+" kg":"—"));
        save.setEnabled(form!=null); save.setAlpha(form==null?0.5f:1f);
        notify.setEnabled(form!=null); quantity.setEnabled(form!=null);
    }
    private String[] lines() { return notify.getText().toString().split("\n",-1); }
    private void beginExport() {
        if(notify.getText().toString().trim().isEmpty() || lines().length>6) {
            notify.setError("Enter the notify party using one to six lines."); notify.requestFocus(); return;
        }
        if(units()<1) { quantity.setError("Enter a positive whole number up to 2147483647."); quantity.requestFocus(); return; }
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(XLSX)
            .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Duel-Taiwan-"+units()+".xlsx"),SAVE);
    }
    @Override public void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==INSTALL_PERMISSION) {
            if(pendingTag!=null && getPackageManager().canRequestPackageInstalls()) installPending();
            else {
                pendingTag=null; pendingDigest=null;
                updateMessage("Update paused. Allow this app to install updates, then check again.");
            }
            return;
        }
        if(result!=RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        try {
            if(request==SAVE) {
                String[] party={"","","","","",""}; String[] input=lines();
                System.arraycopy(input,0,party,0,input.length);
                ByteArrayOutputStream prepared=new ByteArrayOutputStream(); form.export(prepared,party,units());
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {
                    if(out==null) throw new IOException("Destination unavailable.");
                    prepared.writeTo(out);
                }
                status.setText("Excel file exported."); toast("Excel file exported.");
            }
        } catch(Exception e) { new AlertDialog.Builder(this).setTitle("File could not be processed")
            .setMessage(e.getMessage()).setPositiveButton("OK",null).show(); }
    }
    private static byte[] read(InputStream in,int limit) throws IOException {
        if(in==null) throw new IOException("File unavailable.");
        ByteArrayOutputStream out=new ByteArrayOutputStream(); byte[] buf=new byte[8192]; int n;
        while((n=in.read(buf))!=-1) { if(out.size()+n>limit) throw new IOException("File exceeds size limit."); out.write(buf,0,n); }
        return out.toByteArray();
    }
    private void toast(String msg) { Toast.makeText(this,msg,Toast.LENGTH_LONG).show(); }
    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(),0).versionName; }
        catch(Exception e) { throw new IllegalStateException(e); }
    }
    static int compareVersion(String a,String b) {
        String[] x=a.split("\\."), y=b.split("\\.");
        for(int i=0;i<3;i++) { int d=Integer.compare(Integer.parseInt(x[i]),Integer.parseInt(y[i])); if(d!=0) return d; }
        return 0;
    }
    private void checkUpdate(boolean manual) {
        if(AppUpdate.active() || pendingTag!=null) return;
        if(manual) {
            showCheckResult=true;
            updateStatus.setText("Checking GitHub for updates…");
        }
        if(checking) return;
        checking=true;
        new Thread(() -> {
            String tag=null, digest=null, message;
            HttpURLConnection con=null;
            try {
                con=(HttpURLConnection)new URL("https://api.github.com/repos/"+REPO+"/releases/latest").openConnection();
                con.setConnectTimeout(8000); con.setReadTimeout(8000);
                con.setUseCaches(false);
                con.setRequestProperty("User-Agent","DuelShippingForms/"+version());
                try(InputStream in=con.getInputStream()) {
                    JSONObject release=new JSONObject(new String(read(in,1024*1024),"UTF-8"));
                    String candidate=release.getString("tag_name");
                    if(!candidate.matches("v[0-9]{1,3}\\.[0-9]{1,3}\\.[0-9]{1,3}")) throw new IOException();
                    int comparison=compareVersion(candidate.substring(1),version());
                    message=comparison==0 ? "Up to date · "+candidate :
                        "Installed v"+version()+" · Latest on GitHub "+candidate;
                    if(comparison>0) {
                        JSONArray assets=release.getJSONArray("assets");
                        for(int i=0;i<assets.length();i++) {
                            JSONObject asset=assets.getJSONObject(i);
                            if("DuelShippingForms.apk".equals(asset.optString("name")) &&
                                asset.optString("digest").matches("sha256:[0-9a-fA-F]{64}")) {
                                tag=candidate; digest=asset.getString("digest"); break;
                            }
                        }
                        if(tag==null) message="A new version exists. Its APK is not available yet.";
                    }
                }
            } catch(Exception e) { message="Couldn't check GitHub. Try again when connected."; }
            finally { if(con!=null) con.disconnect(); }
            final String found=tag, checksum=digest, msg=message;
            runOnUiThread(() -> {
                checking=false; if(isFinishing()||isDestroyed()) return;
                if(showCheckResult || found!=null) updateStatus.setText(msg);
                showCheckResult=false;
                if(found!=null) new AlertDialog.Builder(this).setTitle("Update to "+found+"?")
                    .setMessage("The app will download and install this release.")
                    .setNegativeButton("Later",null).setPositiveButton("Update",(d,w) -> {
                        pendingTag=found; pendingDigest=checksum;
                        if(getPackageManager().canRequestPackageInstalls()) installPending();
                        else try {
                            startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:"+getPackageName())),INSTALL_PERMISSION);
                        } catch(ActivityNotFoundException e) {
                            pendingTag=null; pendingDigest=null;
                            updateMessage("Allow this app to install updates in Android settings and check again.");
                        }
                    }).show();
            });
        }).start();
    }
    private void installPending() {
        AppUpdate.install(this,"https://github.com/"+REPO+"/releases/download/"+pendingTag+"/DuelShippingForms.apk",pendingDigest);
        pendingTag=null; pendingDigest=null;
    }
    void updateMessage(String message) { updateStatus.setText(message); }
    @Override public void onResume() { super.onResume(); AppUpdate.attach(this); }
    @Override public void onPause() { AppUpdate.detach(this); super.onPause(); }
}
