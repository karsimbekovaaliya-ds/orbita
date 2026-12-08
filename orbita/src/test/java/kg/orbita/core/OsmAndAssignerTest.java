package kg.orbita.core;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OsmAndAssignerTest {

    private static final String XML = """
            <?xml version="1.0" encoding="UTF-8"?>
            <osm version="0.6">
              <node id="1" lat="42.8700" lon="74.5900"/>
              <node id="2" lat="42.8700" lon="74.5950"/>
              <node id="3" lat="42.8700" lon="74.6000"/>
              <node id="4" lat="42.8750" lon="74.5950"/>
              <node id="5" lat="42.9000" lon="74.7000"/>
              <node id="6" lat="42.9010" lon="74.7000"/>
              <way id="10"><nd ref="1"/><nd ref="2"/><nd ref="3"/>
                <tag k="highway" v="residential"/></way>
              <way id="11"><nd ref="2"/><nd ref="4"/>
                <tag k="highway" v="primary"/><tag k="maxspeed" v="60"/><tag k="oneway" v="yes"/></way>
              <way id="12"><nd ref="4"/><nd ref="3"/>
                <tag k="highway" v="secondary"/></way>
              <way id="13"><nd ref="1"/><nd ref="4"/>
                <tag k="highway" v="footway"/></way>
              <way id="14"><nd ref="5"/><nd ref="6"/>
                <tag k="highway" v="residential"/></way>
            </osm>
            """;

    private static RoadGraph load() throws Exception {
        return OsmImporter.load(new ByteArrayInputStream(XML.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void importKeepsDrivableRoadsAndLargestComponent() throws Exception {
        RoadGraph g = load();
        // 1,2,3,4 образуют одну компоненту; 5-6 отдельная и меньше; footway исключен
        assertEquals(4, g.nodeCount());
    }

    @Test
    void importRespectsOneway() throws Exception {
        RoadGraph g = load();
        int n2 = g.nearestNode(42.8700, 74.5950);
        int n4 = g.nearestNode(42.8750, 74.5950);
        assertNotNull(g.bestEdge(n2, n4));
        assertNull(g.bestEdge(n4, n2));
        assertEquals(60.0, g.bestEdge(n2, n4).speedKmh, 1e-9);
    }

    @Test
    void routeFoundOnImportedGraph() throws Exception {
        RoadGraph g = load();
        int a = g.nearestNode(42.8700, 74.5900);
        int b = g.nearestNode(42.8700, 74.6000);
        PathResult p = AStar.path(g, a, b);
        assertNotNull(p);
        assertEquals(Dijkstra.path(g, a, b).timeSec(), p.timeSec(), 1e-9);
    }

    @Test
    void assignerMinimisesTotalCost() {
        // линия 0 - 1 - 2 - 3 - 4, водители у вершин 0 и 4, заказы у 1 и 3
        RoadGraph g = new RoadGraph();
        for (int i = 0; i < 5; i++) g.addNode(42.87, 74.59 + i * 0.002);
        for (int i = 0; i < 4; i++) {
            g.addEdge(i, i + 1, 40);
            g.addEdge(i + 1, i, 40);
        }
        var drivers = List.of(new DriverAssigner.Driver(100, 0, 5.0), new DriverAssigner.Driver(200, 4, 5.0));
        var orders = List.of(new DriverAssigner.Order(1, 1), new DriverAssigner.Order(2, 3));
        DriverAssigner.Result r = DriverAssigner.assign(g, drivers, orders, 2.0);
        assertEquals(100, r.orderToDriver().get(1).intValue());
        assertEquals(200, r.orderToDriver().get(2).intValue());
    }

    @Test
    void ratingBreaksTies() {
        RoadGraph g = new RoadGraph();
        int a = g.addNode(42.87, 74.59);
        int b = g.addNode(42.87, 74.60);
        int c = g.addNode(42.87, 74.61);
        g.addEdge(a, b, 40); g.addEdge(b, a, 40);
        g.addEdge(c, b, 40); g.addEdge(b, c, 40);
        // два водителя на одинаковом расстоянии от заказа в b; побеждает водитель с рейтингом выше
        var drivers = List.of(new DriverAssigner.Driver(1, a, 4.0), new DriverAssigner.Driver(2, c, 5.0));
        var orders = List.of(new DriverAssigner.Order(7, b));
        DriverAssigner.Result r = DriverAssigner.assign(g, drivers, orders, 2.0);
        assertEquals(2, r.orderToDriver().get(7).intValue());
    }
}
