"""Isolated state/math tests. Android renderer and UI still need device verification."""
from pathlib import Path
import tempfile, subprocess, xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[1]
source = root / 'TMessagesProj/src/main/java'
with tempfile.TemporaryDirectory() as tmp:
    tmp = Path(tmp)
    files = {
        'android/content/SharedPreferences.java': '''package android.content;
public interface SharedPreferences { int getInt(String key,int fallback); Editor edit();
interface Editor { Editor putInt(String key,int value); void apply(); } }''',
        'org/telegram/messenger/MessagesController.java': '''package org.telegram.messenger;
import android.content.SharedPreferences;import java.util.HashMap;
public class MessagesController {
 public static HashMap<String,Integer> values=new HashMap<>();public static int saves;
 public static SharedPreferences getGlobalMainSettings(){return new SharedPreferences(){
 public int getInt(String k,int d){return values.getOrDefault(k,d);}
 public Editor edit(){return new Editor(){public Editor putInt(String k,int v){values.put(k,v);return this;}public void apply(){saves++;}};}};}
}''',
        'org/telegram/utils/glass/GlassEngine.java': '''package org.telegram.utils.glass;
public class GlassEngine { public static GlassSettings getCurrentGlassSettings(){return new GlassSettings(true,true);} }''',
        'GlassAppearanceTest.java': '''import org.telegram.utils.glass.*;import org.telegram.messenger.MessagesController;
public class GlassAppearanceTest {
 static int n;static void c(boolean b){n++;if(!b)throw new AssertionError("check "+n);}
 public static void main(String[] args){
 c(GlassAppearanceConfig.getBlur()==50);c(GlassAppearanceConfig.getTint()==50);
 c(GlassAppearanceConfig.blurRadius(36)==36);c(GlassAppearanceConfig.tintColor(0xb8123456)==0xb8123456);
 GlassSettings old=new GlassSettings(true,true);int revision=GlassAppearanceConfig.getGeneration();
 GlassAppearanceConfig.set(0,100,false);c(GlassAppearanceConfig.getBlur()==0);c(GlassAppearanceConfig.blurRadius(36)==0);
 c(GlassAppearanceConfig.tintColor(0xb8123456)==0xff123456);c(MessagesController.saves==0);
 c(GlassAppearanceConfig.getGeneration()>revision);c(!old.equals(new GlassSettings(true,true)));
 GlassAppearanceConfig.set(100,0,true);c(GlassAppearanceConfig.blurRadius(36)==72);c(GlassAppearanceConfig.tintColor(0xb8123456)==0x00123456);
 c(MessagesController.values.get("meeroGlassBlurStrength")==100);c(MessagesController.values.get("meeroGlassTintStrength")==0);
 c(MessagesController.saves==1);GlassAppearanceConfig.set(-20,180,false);c(GlassAppearanceConfig.getBlur()==0);c(GlassAppearanceConfig.getTint()==100);
 GlassAppearanceConfig.set(50,50,true);c(GlassAppearanceConfig.getBlur()==50);c(GlassAppearanceConfig.getTint()==50);
 c(MessagesController.values.size()==2);c(GlassAppearanceConfig.tintColor(0x00123456)==0x00123456);
 c(new GlassSettings(false,false).equals(new GlassSettings(false,false)));
 System.out.println("GLASS_APPEARANCE_STATE_MATH_PASS checks="+n);
 }}'''
    }
    for relative, content in files.items():
        p=tmp/relative;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content)
    for name in ['GlassAppearanceConfig.java','GlassSettings.java']:
        p=tmp/'org/telegram/utils/glass'/name;p.write_text((source/'org/telegram/utils/glass'/name).read_text())
    subprocess.run(['javac','-d',str(tmp/'classes'),*[str(p) for p in tmp.rglob('*.java')]],check=True)
    subprocess.run(['java','-cp',str(tmp/'classes'),'GlassAppearanceTest'],check=True)
keys=['MeeroGlassAppearance','MeeroGlassBlurStrength','MeeroGlassTintStrength','MeeroGlassLivePreview','MeeroGlassTuningHint','MeeroGlassReset','MeeroGlassPreviewNote','MeeroGlassPreviewMessage']
for lang in ['values','values-ar']:
    entries=ET.parse(root/f'TMessagesProj/src/main/res/{lang}/strings.xml').getroot()
    for key in keys:
        matches=[e for e in entries if e.get('name')==key]
        assert len(matches)==1 and matches[0].text,key
print('GLASS_APPEARANCE_EN_AR_RESOURCES_PASS',len(keys))
ui=(source/'org/telegram/ui/GlassAppearanceActivity.java').read_text()
config=(source/'org/telegram/utils/glass/GlassAppearanceConfig.java').read_text()
assert 'setOnSeekBarChangeListener' in ui and 'GlassAppearanceConfig.save();' in ui
assert 'LiteMode.toggle' not in config and 'LiteMode.set' not in config
assert 'glass.setCallback(this)' not in ui # two changing bounds must not cause a redraw loop
print('GLASS_APPEARANCE_STATIC_GUARDS_PASS')
