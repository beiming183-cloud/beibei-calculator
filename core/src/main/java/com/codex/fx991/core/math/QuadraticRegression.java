package com.codex.fx991.core.math;

import java.math.BigDecimal;
import java.math.MathContext;

/** Weighted quadratic least squares in scaled coordinates, without normal equations. */
abstract class QuadraticRegression {
    abstract double estimateY(double x);
    abstract double[] estimateX(double y);

    private static final class Scaled extends QuadraticRegression {
        private final double center, scale, yOrigin, yScale;
        private final double quadratic, linear, constant;

        private Scaled(double center, double scale, double yOrigin, double yScale,
                       double quadratic, double linear, double constant) {
            this.center = center; this.scale = scale; this.yOrigin = yOrigin; this.yScale = yScale;
            this.quadratic = quadratic; this.linear = linear; this.constant = constant;
        }

        @Override double estimateY(double x) {
            double t = (x - center) / scale;
            double value = yOrigin + yScale * ((quadratic * t + linear) * t + constant);
            finite(value);
            return value;
        }

        @Override double[] estimateX(double y) {
            BigDecimal factor = exact(yScale);
            double[] roots = solveInverse(exact(quadratic).multiply(factor), exact(linear).multiply(factor),
                    exact(constant).multiply(factor).add(exact(yOrigin)).subtract(exact(y)));
            for (int i = 0; i < roots.length; i++) { roots[i] = center + scale * roots[i]; finite(roots[i]); }
            return roots;
        }
    }

    static StatisticsEngine.RegressionResult fit(double[] x, double[] y, double[] frequency) {
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY, maxWeight = 0;
        int rows = 0, distinct = 0;
        int[] samples = new int[3];
        for (int i = 0; i < x.length; i++) {
            CalculationBudget.checkpoint();
            if (frequency[i] == 0) continue;
            // Expanded copies of a weighted observation must take the same path.
            if (distinct <= samples.length) {
                int j = 0;
                while (j < distinct && (x[samples[j]] != x[i] || y[samples[j]] != y[i])) j++;
                if (j == distinct) {
                    if (j < samples.length) samples[j] = i;
                    distinct++;
                }
            }
            rows++;
            min = Math.min(min, x[i]); max = Math.max(max, x[i]);
            maxWeight = Math.max(maxWeight, frequency[i]);
        }
        if (rows < 3 || min == max) throw new ArithmeticException("Quadratic regression is singular");
        double scale = (max - min) / 2, center = min + scale;
        finite(scale); finite(center);
        if (scale == 0) throw new ArithmeticException("Quadratic regression scale");
        double origin = y[samples[0]], yScale = 0;
        for (int i = 0; i < y.length; i++) {
            CalculationBudget.checkpoint();
            if (frequency[i] > 0) yScale = Math.max(yScale, Math.abs(y[i] - origin));
        }
        finite(yScale);
        if (yScale == 0) yScale = 1;
        double[][] design = new double[rows][3];
        double[] rhs = new double[rows];
        for (int i = 0, row = 0; i < x.length; i++) {
            CalculationBudget.checkpoint();
            if (frequency[i] == 0) continue;
            double weight = Math.sqrt(frequency[i] / maxWeight);
            if (weight == 0) throw new ArithmeticException("Quadratic weight range");
            double t = (x[i] - center) / scale;
            design[row][0] = t * t * weight;
            design[row][1] = t * weight;
            design[row][2] = weight;
            rhs[row] = ((y[i] - origin) / yScale) * weight;
            row++;
        }
        double[] coefficients = solveQr(design, rhs);
        if (distinct == 3) {
            Interpolant model = new Interpolant(x, y, samples[0], samples[1], samples[2]);
            return new StatisticsEngine.RegressionResult(StatisticsEngine.RegressionType.QUADRATIC,
                    ratio(model.a, model.denominator), ratio(model.b, model.denominator),
                    ratio(model.c, model.denominator), Double.NaN, model);
        }
        Scaled model = new Scaled(center, scale, origin, yScale,
                coefficients[0], coefficients[1], coefficients[2]);
        double a = (model.quadratic * yScale / scale) / scale;
        double localSlope = model.linear * yScale / scale;
        double b = localSlope - 2 * a * center;
        double c = (origin + model.constant * yScale) - localSlope * center + (a * center) * center;
        finite(a); finite(b); finite(c);
        return new StatisticsEngine.RegressionResult(StatisticsEngine.RegressionType.QUADRATIC,
                a, b, c, Double.NaN, model);
    }

    /** Column-pivoted Householder QR, always three columns; loops cooperate with cancellation. */
    private static double[] solveQr(double[][] matrix, double[] rhs) {
        int rows = matrix.length;
        int[] order = {0, 1, 2};
        double referenceNorm = 0;
        for (int column = 0; column < 3; column++) referenceNorm = Math.max(referenceNorm, norm(matrix, 0, column));
        double threshold = referenceNorm * 64 * Math.ulp(1.0) * Math.max(1, Math.sqrt(rows));
        for (int k = 0; k < 3; k++) {
            int pivot = k;
            double largest = norm(matrix, k, k);
            for (int column = k + 1; column < 3; column++) {
                double candidate = norm(matrix, k, column);
                if (candidate > largest) { largest = candidate; pivot = column; }
            }
            if (largest <= threshold) throw new ArithmeticException("Quadratic regression is rank deficient");
            if (pivot != k) {
                int old = order[k]; order[k] = order[pivot]; order[pivot] = old;
                for (double[] row : matrix) {
                    CalculationBudget.checkpoint();
                    double value = row[k]; row[k] = row[pivot]; row[pivot] = value;
                }
            }
            double alpha = -Math.copySign(largest, matrix[k][k]);
            double[] reflector = new double[rows - k];
            reflector[0] = matrix[k][k] - alpha;
            double length = Math.abs(reflector[0]);
            for (int row = k + 1; row < rows; row++) {
                CalculationBudget.checkpoint();
                reflector[row-k] = matrix[row][k];
                length = Math.hypot(length, reflector[row-k]);
            }
            for (int i = 0; i < reflector.length; i++) reflector[i] /= length;
            for (int column = k; column < 3; column++) {
                double dot = 0;
                for (int row = k; row < rows; row++) {
                    CalculationBudget.checkpoint();
                    dot += reflector[row-k] * matrix[row][column];
                }
                for (int row = k; row < rows; row++) matrix[row][column] -= 2 * reflector[row-k] * dot;
            }
            double dot = 0;
            for (int row = k; row < rows; row++) dot += reflector[row-k] * rhs[row];
            for (int row = k; row < rows; row++) {
                CalculationBudget.checkpoint();
                rhs[row] -= 2 * reflector[row-k] * dot;
            }
            matrix[k][k] = alpha;
        }
        double[] pivoted = new double[3], result = new double[3];
        for (int row = 2; row >= 0; row--) {
            double value = rhs[row];
            for (int column = row + 1; column < 3; column++) value -= matrix[row][column] * pivoted[column];
            pivoted[row] = value / matrix[row][row];
            finite(pivoted[row]);
            result[order[row]] = pivoted[row];
        }
        return result;
    }

    private static double norm(double[][] matrix, int start, int column) {
        double result = 0;
        for (int row = start; row < matrix.length; row++) {
            CalculationBudget.checkpoint();
            result = Math.hypot(result, matrix[row][column]);
        }
        return result;
    }

    // Three independent observations determine an interpolant regardless of their
    // positive weights. Keep a common denominator until after the sign test, so
    // neither QR roundoff nor rounding the displayed coefficients moves the vertex.
    private static final class Interpolant extends QuadraticRegression {
        private final BigDecimal a, b, c, denominator;

        Interpolant(double[] x, double[] y, int i, int j, int k) {
            BigDecimal x0 = exact(x[i]), y0 = exact(y[i]);
            BigDecimal u = exact(x[j]).subtract(x0), v = exact(x[k]).subtract(x0);
            BigDecimal du = exact(y[j]).subtract(y0), dv = exact(y[k]).subtract(y0);
            // Solve A*u^2 + B*u = du and A*v^2 + B*v = dv, then shift back.
            BigDecimal det = u.multiply(v).multiply(u.subtract(v));
            if (det.signum() == 0) throw new ArithmeticException("Quadratic regression is singular");
            BigDecimal sign = BigDecimal.valueOf(det.signum());
            denominator = det.abs();
            a = du.multiply(v).subtract(dv.multiply(u)).multiply(sign);
            BigDecimal slope = u.multiply(u).multiply(dv).subtract(v.multiply(v).multiply(du)).multiply(sign);
            b = slope.subtract(a.multiply(x0).multiply(TWO));
            c = denominator.multiply(y0).subtract(x0.multiply(slope.subtract(a.multiply(x0))));
        }

        @Override double estimateY(double x) {
            BigDecimal t = exact(x);
            return ratio(a.multiply(t).add(b).multiply(t).add(c), denominator);
        }

        @Override double[] estimateX(double y) {
            return solveInverse(a, b, c.subtract(denominator.multiply(exact(y))));
        }
    }

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private static BigDecimal exact(double value) {
        finite(value);
        return new BigDecimal(value); // Preserve the actual binary input, including adjacent doubles.
    }

    private static double ratio(BigDecimal numerator, BigDecimal denominator) {
        double result = numerator.divide(denominator, MathContext.DECIMAL128).doubleValue();
        finite(result);
        return result;
    }

    static double[] realRoots(double a, double b, double c, double y) {
        return solveInverse(exact(a), exact(b), exact(c).subtract(exact(y)));
    }

    private static double[] solveInverse(BigDecimal a, BigDecimal b, BigDecimal c) {
        if (a.signum() == 0) {
            if (b.signum() == 0) {
                if (c.signum() == 0) throw new ArithmeticException("Indeterminate regression inverse");
                return new double[0];
            }
            return new double[]{ratio(c.negate(), b)};
        }
        BigDecimal discriminant = b.multiply(b).subtract(a.multiply(c).multiply(BigDecimal.valueOf(4)));
        if (discriminant.signum() < 0) return new double[0];
        if (discriminant.signum() == 0) {
            double root = ratio(b.negate(), a.multiply(TWO));
            return new double[]{root, root};
        }
        // Android 8 lacks BigDecimal.sqrt. Scale by an even power of ten before
        // taking the square root, avoiding underflow/overflow of the discriminant.
        int exponent = (discriminant.precision() - discriminant.scale() - 1) / 2;
        double mantissa = discriminant.scaleByPowerOfTen(-2 * exponent).doubleValue();
        BigDecimal sqrt = exact(Math.sqrt(mantissa)).scaleByPowerOfTen(exponent);
        BigDecimal q = b.abs().add(sqrt).divide(TWO);
        if (b.signum() >= 0) q = q.negate();
        double first = ratio(q, a), second = ratio(c, q);
        return b.signum() >= 0 ? new double[]{second, first} : new double[]{first, second};
    }

    private static void finite(double value) {
        if (!Double.isFinite(value)) throw new ArithmeticException("Quadratic regression range");
    }
}
