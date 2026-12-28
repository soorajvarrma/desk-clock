package android.graphics;
public class RadialGradient extends Shader { float x,y,r;int[] c;float[] s; public RadialGradient(float x,float y,float r,int[] c,float[] s,TileMode t){this.x=x;this.y=y;this.r=r;this.c=c;this.s=s;}
java.awt.Paint awt(){java.awt.Color[] k=new java.awt.Color[c.length];for(int i=0;i<k.length;i++)k[i]=new java.awt.Color(c[i],true);java.awt.geom.Point2D p=new java.awt.geom.Point2D.Float(x,y);return new java.awt.RadialGradientPaint(p,r,p,s,k,java.awt.MultipleGradientPaint.CycleMethod.NO_CYCLE,java.awt.MultipleGradientPaint.ColorSpaceType.SRGB,m.t);} }
