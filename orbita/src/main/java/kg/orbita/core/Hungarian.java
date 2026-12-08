package kg.orbita.core;

import java.util.Arrays;

/**
 * Венгерский алгоритм (задача о назначениях), метод потенциалов, сложность O(n^2 * m).
 * Матрица может быть прямоугольной: если строк больше, чем столбцов, часть строк останется без пары (-1).
 */
public final class Hungarian {

    private Hungarian() {}

    /** rowToCol[i] это столбец, назначенный строке i, или -1. */
    public record Assignment(int[] rowToCol, double totalCost) {}

    public static Assignment solve(double[][] cost) {
        int rows = cost.length;
        if (rows == 0) return new Assignment(new int[0], 0);
        int cols = cost[0].length;
        int[] rowToCol = new int[rows];
        Arrays.fill(rowToCol, -1);
        if (cols == 0) return new Assignment(rowToCol, 0);

        if (rows <= cols) {
            int[] r2c = solveWide(cost, rows, cols);
            System.arraycopy(r2c, 0, rowToCol, 0, rows);
        } else {
            double[][] t = new double[cols][rows];
            for (int i = 0; i < rows; i++)
                for (int j = 0; j < cols; j++) t[j][i] = cost[i][j];
            int[] c2r = solveWide(t, cols, rows);
            for (int c = 0; c < cols; c++) rowToCol[c2r[c]] = c;
        }
        double total = 0;
        for (int i = 0; i < rows; i++) if (rowToCol[i] >= 0) total += cost[i][rowToCol[i]];
        return new Assignment(rowToCol, total);
    }

    /** Случай n <= m: возвращает для каждой строки назначенный столбец. */
    private static int[] solveWide(double[][] a, int n, int m) {
        final double INF = Double.POSITIVE_INFINITY;
        double[] u = new double[n + 1];
        double[] v = new double[m + 1];
        int[] p = new int[m + 1];
        int[] way = new int[m + 1];
        for (int i = 1; i <= n; i++) {
            p[0] = i;
            int j0 = 0;
            double[] minv = new double[m + 1];
            Arrays.fill(minv, INF);
            boolean[] used = new boolean[m + 1];
            do {
                used[j0] = true;
                int i0 = p[j0];
                double delta = INF;
                int j1 = 0;
                for (int j = 1; j <= m; j++) {
                    if (!used[j]) {
                        double cur = a[i0 - 1][j - 1] - u[i0] - v[j];
                        if (cur < minv[j]) {
                            minv[j] = cur;
                            way[j] = j0;
                        }
                        if (minv[j] < delta) {
                            delta = minv[j];
                            j1 = j;
                        }
                    }
                }
                for (int j = 0; j <= m; j++) {
                    if (used[j]) {
                        u[p[j]] += delta;
                        v[j] -= delta;
                    } else {
                        minv[j] -= delta;
                    }
                }
                j0 = j1;
            } while (p[j0] != 0);
            do {
                int j1 = way[j0];
                p[j0] = p[j1];
                j0 = j1;
            } while (j0 != 0);
        }
        int[] rowToCol = new int[n];
        for (int j = 1; j <= m; j++) if (p[j] != 0) rowToCol[p[j] - 1] = j - 1;
        return rowToCol;
    }
}
