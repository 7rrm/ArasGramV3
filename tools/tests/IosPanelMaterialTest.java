import org.telegram.utils.glass.IosPanelMaterial;
public class IosPanelMaterialTest {
  static int checks;
  static void check(boolean value) { checks++; if (!value) throw new AssertionError("check " + checks); }
  public static void main(String[] args) {
    check(IosPanelMaterial.fillColor(true) == 0xc7080808);
    check(IosPanelMaterial.fillColor(false) == 0xb8f7f7f7);
    check(IosPanelMaterial.strokeColor(true) == 0x1fffffff);
    check(IosPanelMaterial.strokeColor(false) == 0x24000000);
    check(IosPanelMaterial.shadowColor(true) == 0x14000000);
    check(IosPanelMaterial.shadowColor(false) == 0x1f000000);
    check(IosPanelMaterial.BLUR_RADIUS_DP == 2f);
    check(IosPanelMaterial.STROKE_WIDTH_DP == 0.8f);
    float[] m = IosPanelMaterial.androidColorMatrix();
    check(m.length == 20);
    check(Math.abs(m[4] - 12.75f) < 0.00001f);
    check(m[4] == m[9] && m[9] == m[14]);
    check(m[18] == 1f && m[19] == 0f);
    check(m[3] == 0f && m[8] == 0f && m[13] == 0f);
    float old = m[0]; m[0] = 99f;
    check(IosPanelMaterial.androidColorMatrix()[0] == old);
    float[] ios = {2.6705f,-1.1087999f,-0.1117f,0,.049999997f,
      -.3295f,1.8914f,-.111899994f,0,.049999997f,
      -.3297f,-1.1084f,2.8881f,0,.049999997f,0,0,0,1,0};
    m = IosPanelMaterial.androidColorMatrix();
    // Compare normalized Core Animation output with Android 8-bit output, including offsets.
    for (int r=0;r<=255;r+=51) for(int g=0;g<=255;g+=51) for(int b=0;b<=255;b+=51) {
      for(int row=0;row<3;row++) {
        int i=row*5;
        float expected=(ios[i]*r/255f+ios[i+1]*g/255f+ios[i+2]*b/255f+ios[i+4])*255f;
        float actual=m[i]*r+m[i+1]*g+m[i+2]*b+m[i+4];
        check(Math.abs(expected-actual)<0.0002f);
      }
    }
    System.out.println("IOS_PANEL_PARAMETER_AND_MATRIX_TESTS_PASS checks="+checks);
  }
}
