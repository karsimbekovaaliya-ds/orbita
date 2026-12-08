package kg.orbita.core;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Импорт дорожной сети из файла OpenStreetMap в формате XML (.osm).
 * Берутся только автомобильные дороги; скорость берется из тега maxspeed или по типу дороги.
 * Данные OpenStreetMap: © участники OpenStreetMap, лицензия ODbL.
 */
public final class OsmImporter {

    private OsmImporter() {}

    private static final Set<String> ALLOWED = Set.of(
            "motorway", "trunk", "primary", "secondary", "tertiary", "unclassified", "residential",
            "living_street", "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link");

    private static final Map<String, Double> DEFAULT_SPEED = Map.ofEntries(
            Map.entry("motorway", 80.0), Map.entry("motorway_link", 60.0),
            Map.entry("trunk", 60.0), Map.entry("trunk_link", 50.0),
            Map.entry("primary", 60.0), Map.entry("primary_link", 40.0),
            Map.entry("secondary", 50.0), Map.entry("secondary_link", 40.0),
            Map.entry("tertiary", 40.0), Map.entry("tertiary_link", 30.0),
            Map.entry("unclassified", 40.0), Map.entry("residential", 30.0),
            Map.entry("living_street", 20.0));

    private static final class RawWay {
        final List<Long> refs = new ArrayList<>();
        final Map<String, String> tags = new HashMap<>();
    }

    public static RoadGraph load(Path file) throws IOException, XMLStreamException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 16)) {
            return load(in);
        }
    }

    public static RoadGraph load(InputStream in) throws XMLStreamException {
        XMLInputFactory f = XMLInputFactory.newFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        XMLStreamReader r = f.createXMLStreamReader(in);

        Map<Long, double[]> nodes = new HashMap<>();
        List<RawWay> ways = new ArrayList<>();
        RawWay cur = null;
        while (r.hasNext()) {
            int ev = r.next();
            if (ev == XMLStreamConstants.START_ELEMENT) {
                switch (r.getLocalName()) {
                    case "node" -> nodes.put(Long.parseLong(r.getAttributeValue(null, "id")),
                            new double[]{Double.parseDouble(r.getAttributeValue(null, "lat")),
                                    Double.parseDouble(r.getAttributeValue(null, "lon"))});
                    case "way" -> cur = new RawWay();
                    case "nd" -> { if (cur != null) cur.refs.add(Long.parseLong(r.getAttributeValue(null, "ref"))); }
                    case "tag" -> { if (cur != null) cur.tags.put(r.getAttributeValue(null, "k"), r.getAttributeValue(null, "v")); }
                    default -> { }
                }
            } else if (ev == XMLStreamConstants.END_ELEMENT && r.getLocalName().equals("way")) {
                if (cur != null && isDrivable(cur.tags)) ways.add(cur);
                cur = null;
            }
        }
        r.close();

        RoadGraph g = new RoadGraph();
        Map<Long, Integer> index = new HashMap<>();
        for (RawWay w : ways) {
            double speed = speedOf(w.tags);
            int dir = onewayDir(w.tags);
            for (int i = 1; i < w.refs.size(); i++) {
                long a = w.refs.get(i - 1);
                long b = w.refs.get(i);
                if (a == b) continue;
                double[] pa = nodes.get(a);
                double[] pb = nodes.get(b);
                if (pa == null || pb == null) continue;
                int ia = index.computeIfAbsent(a, k -> g.addNode(pa[0], pa[1]));
                int ib = index.computeIfAbsent(b, k -> g.addNode(pb[0], pb[1]));
                if (dir != -1) g.addEdge(ia, ib, speed);
                if (dir != 1) g.addEdge(ib, ia, speed);
            }
        }
        return GraphUtils.largestStronglyConnected(g);
    }

    private static boolean isDrivable(Map<String, String> tags) {
        String hw = tags.get("highway");
        if (hw == null || !ALLOWED.contains(hw)) return false;
        String access = tags.get("access");
        return access == null || !(access.equals("no") || access.equals("private"));
    }

    /** 0 это двустороннее движение, 1 это только вперед, -1 это только назад. */
    private static int onewayDir(Map<String, String> tags) {
        String ow = tags.get("oneway");
        if (ow != null) {
            switch (ow) {
                case "yes", "true", "1": return 1;
                case "-1", "reverse": return -1;
                case "no", "false", "0": return 0;
                default: break;
            }
        }
        if ("roundabout".equals(tags.get("junction"))) return 1;
        String hw = tags.get("highway");
        if (ow == null && ("motorway".equals(hw) || "motorway_link".equals(hw))) return 1;
        return 0;
    }

    private static double speedOf(Map<String, String> tags) {
        String ms = tags.get("maxspeed");
        if (ms != null) {
            try {
                StringBuilder digits = new StringBuilder();
                for (char c : ms.toCharArray()) {
                    if (Character.isDigit(c) || c == '.') digits.append(c); else if (digits.length() > 0) break;
                }
                double v = Double.parseDouble(digits.toString());
                if (ms.toLowerCase().contains("mph")) v *= 1.609344;
                if (v >= 5 && v <= 130) return v;
            } catch (NumberFormatException ignored) {
                // используем скорость по умолчанию
            }
        }
        return DEFAULT_SPEED.getOrDefault(tags.get("highway"), 40.0);
    }
}
