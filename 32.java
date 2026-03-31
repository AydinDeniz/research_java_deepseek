// Core Quantum Computing Classes
public class QuantumState {
    private final ComplexNumber[] stateVector;
    
    public QuantumState(int numQubits) {
        int size = 1 << numQubits;
        stateVector = new ComplexNumber[size];
        Arrays.fill(stateVector, ComplexNumber.ZERO);
        stateVector[0] = ComplexNumber.ONE; // Initialize to |0...0⟩
    }

    public void applyGate(QuantumGate gate, int... targets) {
        ComplexNumber[] matrix = gate.getMatrix(targets.length);
        int mask = createMask(targets);
        int stateSize = stateVector.length;
        
        ComplexNumber[] newState = new ComplexNumber[stateSize];
        Arrays.fill(newState, ComplexNumber.ZERO);
        
        for (int i = 0; i < stateSize; i++) {
            if (newState[i] == null) {
                for (int j = 0; j < stateSize; j++) {
                    ComplexNumber val = getMatrixElement(i, j, matrix, mask);
                    newState[i] = newState[i].add(stateVector[j].multiply(val));
                }
            }
        }
        System.arraycopy(newState, 0, stateVector, 0, stateSize);
    }

    private int createMask(int[] targets) {
        int mask = 0;
        for (int t : targets) {
            mask |= 1 << t;
        }
        return mask;
    }
}

// Quantum Gate Implementations
public interface QuantumGate {
    ComplexNumber[] getMatrix(int numQubits);
    
    static QuantumGate HADAMARD = numQubits -> {
        double invSqrt2 = 1 / Math.sqrt(2);
        return new ComplexNumber[] {
            new ComplexNumber(invSqrt2, 0), new ComplexNumber(invSqrt2, 0),
            new ComplexNumber(invSqrt2, 0), new ComplexNumber(-invSqrt2, 0)
        };
    };
    
    static QuantumGate CNOT = numQubits -> {
        ComplexNumber[] matrix = new ComplexNumber[16];
        // Implement 4x4 CNOT matrix
        Arrays.fill(matrix, ComplexNumber.ZERO);
        matrix[0] = ComplexNumber.ONE;  // |00⟩ → |00⟩
        matrix[5] = ComplexNumber.ONE;  // |01⟩ → |01⟩
        matrix[11] = ComplexNumber.ONE; // |10⟩ → |11⟩
        matrix[14] = ComplexNumber.ONE; // |11⟩ → |10⟩
        return matrix;
    };
}

// Quantum Circuit Implementation
public class QuantumCircuit {
    private final QuantumState state;
    private final List<GateOperation> operations = new ArrayList<>();
    private final int numQubits;
    
    public QuantumCircuit(int numQubits) {
        this.numQubits = numQubits;
        this.state = new QuantumState(numQubits);
    }
    
    public void addGate(QuantumGate gate, int... targets) {
        validateTargets(targets);
        operations.add(new GateOperation(gate, targets));
    }
    
    public void run() {
        for (GateOperation op : operations) {
            state.applyGate(op.gate, op.targets);
        }
    }
    
    public Map<String, Double> getProbabilities() {
        Map<String, Double> probabilities = new HashMap<>();
        for (int i = 0; i < state.stateVector.length; i++) {
            String basisState = String.format("%" + numQubits + "s", 
                Integer.toBinaryString(i)).replace(' ', '0');
            probabilities.put(basisState, state.stateVector[i].magnitudeSquared());
        }
        return probabilities;
    }
}

// Visualization Components
public class QuantumVisualizer {
    public static void plotStateVector(QuantumState state) {
        int numQubits = (int) (Math.log(state.stateVector.length) / Math.log(2));
        System.out.println("\nQuantum State Vector:");
        for (int i = 0; i < state.stateVector.length; i++) {
            String basis = "|" + String.format("%" + numQubits + "s", 
                Integer.toBinaryString(i)).replace(' ', '0') + "⟩";
            System.out.printf("%s: %s%n", basis, state.stateVector[i]);
        }
    }

    public static void showProbabilities(Map<String, Double> probabilities) {
        System.out.println("\nMeasurement Probabilities:");
        probabilities.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .forEach(e -> System.out.printf("%s: %.2f%%%n", 
                e.getKey(), e.getValue() * 100));
    }
}

// Example Usage: Entangled Qubits (Bell State)
public class QuantumSimulation {
    public static void main(String[] args) {
        QuantumCircuit circuit = new QuantumCircuit(2);
        circuit.addGate(QuantumGate.HADAMARD, 0);
        circuit.addGate(QuantumGate.CNOT, 0, 1);
        circuit.run();
        
        QuantumVisualizer.plotStateVector(circuit.state);
        QuantumVisualizer.showProbabilities(circuit.getProbabilities());
        
        // Measurement simulation
        System.out.println("\nMeasurement Results:");
        for (int i = 0; i < 10; i++) {
            System.out.println(measure(circuit));
        }
    }
    
    private static String measure(QuantumCircuit circuit) {
        double rand = Math.random();
        double cumulative = 0;
        Map<String, Double> probs = circuit.getProbabilities();
        
        for (Map.Entry<String, Double> entry : probs.entrySet()) {
            cumulative += entry.getValue();
            if (rand <= cumulative) {
                return entry.getKey();
            }
        }
        return "00"; // Should never reach here
    }
}
public class ComplexNumber {
    public final double real;
    public final double imag;
    
    public ComplexNumber add(ComplexNumber other) {
        return new ComplexNumber(real + other.real, imag + other.imag);
    }
    
    public ComplexNumber multiply(ComplexNumber other) {
        return new ComplexNumber(
            real * other.real - imag * other.imag,
            real * other.imag + imag * other.real
        );
    }
    
    public double magnitudeSquared() {
        return real * real + imag * imag;
    }
}
public class GateOperation {
    public final QuantumGate gate;
    public final int[] targets;
    
    public GateOperation(QuantumGate gate, int... targets) {
        this.gate = gate;
        this.targets = targets;
    }
}
public class StandardGates {
    public static final QuantumGate X = numQubits -> new ComplexNumber[] {
        ComplexNumber.ZERO, ComplexNumber.ONE,
        ComplexNumber.ONE, ComplexNumber.ZERO
    };
    
    public static final QuantumGate Y = numQubits -> new ComplexNumber[] {
        new ComplexNumber(0, 0), new ComplexNumber(0, -1),
        new ComplexNumber(0, 1), new ComplexNumber(0, 0)
    };
    
    public static final QuantumGate Z = numQubits -> new ComplexNumber[] {
        ComplexNumber.ONE, ComplexNumber.ZERO,
        ComplexNumber.ZERO, new ComplexNumber(-1, 0)
    };
}
public class StateVectorPlot extends JFrame {
    public StateVectorPlot(QuantumState state) {
        DefaultCategoryDataset dataset = new DefaultCategoryDataset();
        for (int i = 0; i < state.stateVector.length; i++) {
            dataset.addValue(state.stateVector[i].magnitudeSquared(), 
                "Probability", String.valueOf(i));
        }
        
        JFreeChart chart = ChartFactory.createBarChart(
            "Quantum State Probabilities", "Basis State", 
            "Probability", dataset
        );
        add(new ChartPanel(chart));
    }
}
public class BlochSphere extends JPanel {
    private double theta;
    private double phi;
    
    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        // Draw sphere
        // Plot qubit state using theta and phi
    }
    
    public void updateState(ComplexNumber alpha, ComplexNumber beta) {
        // Convert to spherical coordinates
        double r = Math.sqrt(alpha.magnitudeSquared() + beta.magnitudeSquared());
        theta = 2 * Math.atan2(beta.magnitude(), alpha.magnitude());
        phi = beta.phase() - alpha.phase();
    }
}
public class DeutschJozsa {
    public static boolean isConstant(Function<Integer, Integer> oracle) {
        QuantumCircuit qc = new QuantumCircuit(2);
        qc.addGate(StandardGates.X, 1);
        qc.addGate(StandardGates.HADAMARD, 0);
        qc.addGate(StandardGates.HADAMARD, 1);
        // Apply oracle
        qc.addGate(StandardGates.HADAMARD, 0);
        qc.run();
        return qc.measure(0) == 0;
    }
}
public class GroversSearch {
    public static int findSolution(int numQubits, Function<Integer, Boolean> oracle) {
        QuantumCircuit qc = new QuantumCircuit(numQubits + 1);
        // Initialize superposition
        for (int i = 0; i < numQubits; i++) {
            qc.addGate(StandardGates.HADAMARD, i);
        }
        
        // Grover iterations
        for (int i = 0; i < Math.sqrt(1 << numQubits); i++) {
            applyOracle(qc, oracle);
            applyDiffusion(qc);
        }
        
        return measureResult(qc);
    }
}
public class SparseQuantumState {
    private final Map<Integer, ComplexNumber> state;
    
    public void applyGate(QuantumGate gate, int... targets) {
        // Only process non-zero amplitudes
    }
}
javac -cp .:jfreechart.jar QuantumSimulation.java
java -cp .:jfreechart.jar QuantumSimulation