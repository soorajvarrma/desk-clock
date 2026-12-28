package android.graphics;
public class Shader { public enum TileMode{CLAMP,REPEAT,MIRROR} Matrix m=new Matrix(); public void setLocalMatrix(Matrix x){m=x;} java.awt.Paint awt(){return null;} }
