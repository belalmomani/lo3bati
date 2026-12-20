package com.star4droid.star2d.remote;

// Added for Lo3bati: lets the simple-mode "action cards" write scene events and variables by reusing the
// same code the AI/remote tools use (BlockBuilder, BlockModel, EditTools.variables). Call from a background thread.

import android.content.Context;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.google.gson.JsonParser;
import com.star4droid.star2d.Helpers.PropertySet;
import com.star4droid.star2d.ui.Bridge;
import com.star4droid.star2d.Helpers.editor.Project;
import com.star4droid.star2d.editor.LibgdxEditor;
import com.star4droid.star2d.ui.blocks.BlockCatalog;
import com.star4droid.star2d.ui.blocks.BlockModel;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

public final class CardOps {
    private CardOps() {}

    /** Names of the elements of the open scene (read from the saved scene file). */
    public static ArrayList<String> elementNames() throws Exception {
        return Gl.run(() -> {
            LibgdxEditor ed = Proj.editor();
            Project p = ed.getProject();
            ArrayList<String> out = new ArrayList<>();
            for (LinkedHashMap<String, String> m : CoreTools.fileElements(p, ed.getScene())) {
                String n = m.get("name");
                if (n != null && !n.isEmpty()) out.add(n);
            }
            return out;
        });
    }

    /**
     * Appends the blocks (JSON array like the AI tools use) to the END of the scene event, keeping what is already
     * there, and creates the variables that do not exist yet ({name, type, value}). Returns the scene name.
     */
    public static String addToSceneEvent(Context c, String event, String blocksJson, String[][] vars) throws Exception {
        return writeEvent(c, "", event, blocksJson, vars);
    }

    /** Same as {@link #addToSceneEvent} but for an event of one element (for example onTouchStart of a button). */
    public static String addToElementEvent(Context c, String element, String event, String blocksJson) throws Exception {
        return writeEvent(c, element, event, blocksJson, null);
    }

    private static String writeEvent(Context c, final String element, String event, String blocksJson, String[][] vars) throws Exception {
        final JsonArray blocks = JsonParser.parseString(blocksJson).getAsJsonArray();
        // A marker written with the blocks lets us skip the same cards when they are applied twice.
        final String marker = "Lo3bati-card:" + Integer.toHexString(blocksJson.hashCode());
        if (vars != null && vars.length > 0) {
            JsonArray ops = new JsonArray();
            for (String[] v : vars) {
                JsonObject o = new JsonObject();
                o.addProperty("op", "add");
                o.addProperty("name", v[0]);
                o.addProperty("type", v[1]);
                o.addProperty("value", v[2]);
                ops.add(o);
            }
            JsonObject a = new JsonObject();
            a.add("ops", ops);
            EditTools.variables(a); // a variable that already exists is simply kept
        }
        return Gl.run(() -> {
            BlockCatalog.load(c);
            LibgdxEditor ed = Proj.editor();
            Project p = ed.getProject();
            String scene = ed.getScene();
            File vf = new File(p.getEventPath(scene, element, event) + ".visual");
            if (vf.exists() && readText(vf).contains(marker)) return "SKIPPED"; // already applied
            JsonArray marked = new JsonArray();
            JsonObject mk = new JsonObject();
            mk.addProperty("block", "codeLine");
            JsonObject mf = new JsonObject();
            mf.addProperty("code", "/* " + marker + " */");
            mk.add("fields", mf);
            marked.add(mk);
            for (int i = 0; i < blocks.size(); i++) marked.add(blocks.get(i));
            BlockModel add = BlockBuilder.build(marked);
            BlockModel m = add;
            if (vf.exists() && vf.length() > 2) {
                BlockModel old = BlockModel.load(vf);
                if (!old.heads.isEmpty() && !add.heads.isEmpty()) {
                    old.heads.get(0).tail().next = add.heads.get(0).next;
                    m = old;
                }
            }
            if (vf.getParentFile() != null) vf.getParentFile().mkdirs();
            m.save(vf);
            return scene;
        });
    }
    private static String readText(File f) {
        try (java.io.FileInputStream in = new java.io.FileInputStream(f); java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] b = new byte[8192];
            int r;
            while ((r = in.read(b)) != -1) out.write(b, 0, r);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /** {name, TYPE} of every element of the open scene (TYPE such as BOX, CIRCLE, JOYSTICK), read from the live scene. */
    public static ArrayList<String[]> elementKinds() throws Exception {
        final ArrayList<String> names = elementNames();
        return Gl.run(() -> {
            ArrayList<String[]> out = new ArrayList<>();
            for (String n : names) {
                Actor actor = Bridge.actor(n);
                if (actor == null) continue;
                Map<String, String> live = Bridge.snapshot(PropertySet.getPropertySet(actor));
                out.add(new String[]{n, String.valueOf(live.get("TYPE"))});
            }
            return out;
        });
    }

    /** Sets properties of one element, for example {"width":300,"height":300}. */
    public static void setProps(String name, String propsJson) throws Exception {
        JsonObject o = new JsonObject();
        o.addProperty("op", "set");
        o.addProperty("name", name);
        o.add("props", JsonParser.parseString(propsJson).getAsJsonObject());
        JsonArray ops = new JsonArray();
        ops.add(o);
        JsonObject a = new JsonObject();
        a.add("ops", ops);
        EditTools.elements(a);
    }
    /** A free element name based on {@code base} (base1, base2...), checked against the live scene. */
    public static String uniqueName(String base) throws Exception {
        return Gl.run(() -> {
            for (int i = 1; i < 1000; i++) {
                if (Bridge.actor(base + i) == null) return base + i;
            }
            return base + System.currentTimeMillis();
        });
    }

    /** Adds one element (type such as BOX) with properties, using the same operation the AI tools use, and checks that it exists. */
    public static void addElement(String name, String type, String propsJson) throws Exception {
        JsonObject o = new JsonObject();
        o.addProperty("op", "add");
        o.addProperty("type", type);
        o.addProperty("name", name);
        o.add("props", JsonParser.parseString(propsJson).getAsJsonObject());
        JsonArray ops = new JsonArray();
        ops.add(o);
        JsonObject a = new JsonObject();
        a.add("ops", ops);
        EditTools.elements(a);
        boolean ok = Gl.run(() -> Bridge.actor(name) != null);
        if (!ok) throw new Exception("لم تُضَف الصورة إلى اللعبة. جرّب مرة أخرى.");
    }
}
