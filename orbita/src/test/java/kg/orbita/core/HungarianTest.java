package kg.orbita.core;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class HungarianTest {

    /** Полный перебор: каждой строке свой столбец; если строк больше, часть строк без пары. */
    static double brute(double[][] c) {
        int n = c.length, m = c[0].length;
        return rec(c, 0, new boolean[m], n, m);
    }

    private static double rec(double[][] c, int row, boolean[] used, int n, int m) {
        if (row == n) return 0;
        double best = Double.POSITIVE_INFINITY;
        int freeCols = 0;
        for (boolean u : used) if (!u) freeCols++;
        int rowsLeft = n - row;
        if (rowsLeft > freeCols) best = rec(c, row + 1, used, n, m);   // строка остается без пары
        for (int j = 0; j < m; j++) {
            if (used[j]) continue;
            used[j] = true;
            best = Math.min(best, c[row][j] + rec(c, row + 1, used, n, m));
            used[j] = false;
        }
        return best;
    }

    @Test
    void matchesBruteForceOnRandomMatrices() {
        Random rnd = new Random(42);
        int[][] shapes = {{1, 1}, {3, 3}, {4, 4}, {5, 5}, {3, 6}, {4, 7}, {6, 6}};
        for (int[] sh : shapes) {
            for (int rep = 0; rep < 30; rep++) {
                double[][] c = new double[sh[0]][sh[1]];
                for (double[] row : c) for (int j = 0; j < row.length; j++) row[j] = rnd.nextInt(50);
                Hungarian.Assignment a = Hungarian.solve(c);
                assertEquals(brute(c), a.totalCost(), 1e-9);
                boolean[] used = new boolean[sh[1]];
                for (int col : a.rowToCol()) {
                    assertTrue(col >= 0);
                    assertFalse(used[col]);
                    used[col] = true;
                }
            }
        }
    }

    @Test
    void moreRowsThanColumnsLeavesSomeRowsUnassigned() {
        Random rnd = new Random(5);
        for (int rep = 0; rep < 30; rep++) {
            double[][] c = new double[5][3];
            for (double[] row : c) for (int j = 0; j < row.length; j++) row[j] = rnd.nextInt(30);
            Hungarian.Assignment a = Hungarian.solve(c);
            int assigned = 0;
            for (int col : a.rowToCol()) if (col >= 0) assigned++;
            assertEquals(3, assigned);
            assertEquals(brute(c), a.totalCost(), 1e-9);
        }
    }

    @Test
    void knownExample() {
        double[][] c = {{4, 1, 3}, {2, 0, 5}, {3, 2, 2}};
        Hungarian.Assignment a = Hungarian.solve(c);
        assertEquals(5.0, a.totalCost(), 1e-9);
    }
}
