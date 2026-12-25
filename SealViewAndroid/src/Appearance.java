package in.sealview.reader;

import com.tom_roush.pdfbox.cos.*;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

final class Appearance {
    private static COSDictionary dict(COSDictionary parent, String name) {
        return (COSDictionary)parent.getDictionaryObject(name);
    }
    private static COSDictionary objects(COSDictionary parent) {
        return dict(dict(parent,"Resources"),"XObject");
    }
    private static COSStream cloneForm(PDDocument doc, COSStream old) throws IOException {
        COSStream copy = doc.getDocument().createCOSStream();
        copy.addAll(old);
        COSDictionary res = new COSDictionary(dict(old,"Resources"));
        res.setItem("XObject",new COSDictionary(objects(old)));
        copy.setItem("Resources",res);
        try (InputStream in = old.createRawInputStream(); OutputStream out = copy.createRawOutputStream()) {
            byte[] buf = new byte[8192];
            int count;
            while ((count=in.read(buf))!=-1) out.write(buf,0,count);
        }
        return copy;
    }

    private static COSStream layer(PDDocument doc, COSDictionary old, boolean tick) throws IOException {
        COSStream form = doc.getDocument().createCOSStream();
        form.setName("Type","XObject");
        form.setName("Subtype","Form");
        COSArray box = (COSArray)old.getDictionaryObject("BBox");
        form.setItem("BBox",box);
        if (old.containsKey("Matrix")) form.setItem("Matrix",old.getItem("Matrix"));
        float[] b = box.toFloatArray();
        float x=Math.min(b[0],b[2]), y=Math.min(b[1],b[3]);
        float w=Math.abs(b[2]-b[0]), h=Math.abs(b[3]-b[1]), size=Math.min(w,h);
        if (size<=0) throw new IOException("Empty layer");
        COSDictionary resources = new COSDictionary();
        form.setItem("Resources",resources);
        String commands;
        if (tick) {
            String path = "12 41 m 21 53 l 41 31 l 75 89 l 88 81 l 40 13 l h ";
            commands = String.format(Locale.US,"q %f 0 0 %f %f %f cm ",
                size/100,size/100,x+(w-size)/2,y+(h-size)/2)
                +"q 1 0 0 1 2.5 -4 cm 0 g "+path+"f Q 0 .74901961 0 rg 0 G 1 w 0 j "+path+"B Q";
        } else {
            COSDictionary font=new COSDictionary(), fonts=new COSDictionary();
            font.setName("Type","Font");
            font.setName("Subtype","Type1");
            font.setName("BaseFont","Helvetica");
            fonts.setItem("F",font);
            resources.setItem("Font",fonts);
            float pt=Math.min(w*.146f,h*.79f);
            commands = String.format(Locale.US,"q 0 g BT /F %f Tf %f %f Td (Signature valid) Tj ET Q",
                pt,x+w*.006f,y+h-pt);
        }
        try (OutputStream out=form.createOutputStream()) {
            out.write(commands.getBytes(StandardCharsets.US_ASCII));
        }
        return form;
    }

    // Operate only on a private rendering copy of the field whose signature passed.
    static boolean apply(PDDocument doc, SignatureCheck check) {
        if (check.verified==null) return false;
        try {
            for (PDSignatureField field: doc.getSignatureFields()) {
                if (field.getSignature()==null ||
                    field.getSignature().getCOSObject()!=check.verified.getCOSObject() ||
                    field.getWidgets().size()!=1) continue;
                COSDictionary widget=field.getWidgets().get(0).getCOSObject();
                COSStream normal=cloneForm(doc,(COSStream)dict(dict(widget,"AP"),"N"));
                COSStream frame=normal;
                if (objects(normal).containsKey("FRM")) {
                    frame=cloneForm(doc,(COSStream)dict(objects(normal),"FRM"));
                    objects(normal).setItem("FRM",frame);
                }
                COSDictionary layers=objects(frame);
                if (!layers.containsKey("n2")) return false;
                layers.setItem("n1",layer(doc,dict(layers,"n1"),true));
                layers.setItem("n4",layer(doc,dict(layers,"n4"),false));
                COSDictionary newAP=new COSDictionary();
                newAP.setItem("N",normal);
                widget.setItem("AP",newAP);
                return true;
            }
        } catch (Exception unsupported) {
            // Keep the original artwork when the field isn't a supported legacy layout.
        }
        return false;
    }
}
