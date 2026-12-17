package vn.hrmpig.payroll.internal.service.formula;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.dto.FormulaNode;
import vn.hrmpig.payroll.internal.dto.FormulaNode.BinaryNode;
import vn.hrmpig.payroll.internal.dto.FormulaNode.CallNode;
import vn.hrmpig.payroll.internal.dto.FormulaNode.CompareNode;
import vn.hrmpig.payroll.internal.dto.FormulaNode.LogicalNode;
import vn.hrmpig.payroll.internal.dto.FormulaNode.UnaryNegNode;
import vn.hrmpig.payroll.internal.dto.FormulaNode.VariableNode;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.payroll.internal.service.formula.FormulaParser.FormulaParseException;
import vn.hrmpig.shared.BusinessException;

/**
 * Validates a complete formula set: code uniqueness, allowed variables, DFS cycle detection, and
 * Kahn topological evaluation order (BR-26, ADR-0007).
 */
@Component
public class FormulaSetValidator {

  public static final int MAX_ITEMS = 100;
  private static final Pattern CODE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]{0,49}$");

  private final FormulaParser parser;

  /** Creates a validator backed by {@code parser}. */
  public FormulaSetValidator(FormulaParser parser) {
    this.parser = parser;
  }

  /** One validated formula item with its parsed AST. */
  public record ValidatedItem(
      String code,
      String name,
      FormulaItemKind kind,
      int displayOrder,
      String expression,
      FormulaNode ast) {}

  /** Complete validated set with deterministic topological evaluation order. */
  public record ValidatedFormulaSet(List<ValidatedItem> items, List<String> evaluationOrder) {
    /** Defensive copy of items and evaluation order. */
    public ValidatedFormulaSet {
      items = List.copyOf(items);
      evaluationOrder = List.copyOf(evaluationOrder);
    }
  }

  /** Validates syntax, variables, cycles (DFS), and topological ordering (Kahn). */
  public ValidatedFormulaSet validate(List<FormulaItemSpec> specs) {
    checkSize(specs);
    Map<String, FormulaItemSpec> byCode = indexAndCheckCodes(specs);
    List<ValidatedItem> parsed = parseAll(specs);
    Map<String, Set<String>> depsByItem = checkVariablesAndBuildDeps(parsed, byCode.keySet());
    detectCycleDfs(parsed, depsByItem);
    List<String> order = topologicalOrderKahn(parsed, depsByItem);
    List<ValidatedItem> sortedDisplay =
        parsed.stream().sorted(Comparator.comparingInt(ValidatedItem::displayOrder)).toList();
    return new ValidatedFormulaSet(sortedDisplay, order);
  }

  private static void checkSize(List<FormulaItemSpec> specs) {
    if (specs == null || specs.isEmpty()) {
      throw new BusinessException(
          PayrollErrorCode.FORMULA_SET_EMPTY, "Formula set must contain at least one item");
    }
    if (specs.size() > MAX_ITEMS) {
      throw new BusinessException(
          PayrollErrorCode.FORMULA_SET_TOO_LARGE,
          "Formula set cannot exceed " + MAX_ITEMS + " items");
    }
  }

  private static Map<String, FormulaItemSpec> indexAndCheckCodes(List<FormulaItemSpec> specs) {
    Map<String, FormulaItemSpec> byCode = new LinkedHashMap<>();
    for (FormulaItemSpec spec : specs) {
      String code = spec.code() == null ? "" : spec.code().strip();
      if (!CODE_PATTERN.matcher(code).matches()) {
        throw new BusinessException(
            PayrollErrorCode.FORMULA_SYNTAX_ERROR,
            "Invalid formula item code: " + code,
            Map.of("itemCode", code));
      }
      if (SystemVariables.isReserved(code)) {
        throw new BusinessException(
            PayrollErrorCode.FORMULA_RESERVED_CODE,
            "Item code '" + code + "' conflicts with a system variable or keyword",
            Map.of("itemCode", code));
      }
      if (byCode.putIfAbsent(code, spec) != null) {
        throw new BusinessException(
            PayrollErrorCode.FORMULA_DUPLICATE_CODE,
            "Duplicate formula item code: " + code,
            Map.of("itemCode", code));
      }
    }
    return byCode;
  }

  private List<ValidatedItem> parseAll(List<FormulaItemSpec> specs) {
    List<ValidatedItem> result = new ArrayList<>(specs.size());
    for (FormulaItemSpec spec : specs) {
      try {
        FormulaNode ast = parser.parse(spec.expression());
        result.add(
            new ValidatedItem(
                spec.code().strip(),
                spec.name().strip(),
                spec.kind(),
                spec.displayOrder(),
                spec.expression(),
                ast));
      } catch (FormulaParseException ex) {
        Map<String, Object> props = new LinkedHashMap<>();
        props.put("itemCode", spec.code());
        props.put("startOffset", ex.start());
        props.put("endOffset", ex.end());
        if (ex.token() != null) {
          props.put("token", ex.token());
        }
        throw new BusinessException(ex.errorCode(), ex.getMessage(), props);
      }
    }
    return result;
  }

  private static Map<String, Set<String>> checkVariablesAndBuildDeps(
      List<ValidatedItem> items, Set<String> itemCodes) {
    Map<String, Set<String>> depsByItem = new LinkedHashMap<>();
    for (ValidatedItem item : items) {
      List<VariableNode> refs = new ArrayList<>();
      collectVariables(item.ast(), refs);
      Set<String> deps = new LinkedHashSet<>();
      for (VariableNode ref : refs) {
        if (itemCodes.contains(ref.name())) {
          deps.add(ref.name());
        } else if (!SystemVariables.isSystemVariable(ref.name())) {
          throw new BusinessException(
              PayrollErrorCode.FORMULA_UNKNOWN_VARIABLE,
              "Unknown variable '" + ref.name() + "' in item '" + item.code() + "'",
              Map.of(
                  "itemCode",
                  item.code(),
                  "variable",
                  ref.name(),
                  "startOffset",
                  ref.start(),
                  "endOffset",
                  ref.end()));
        }
      }
      depsByItem.put(item.code(), deps);
    }
    return depsByItem;
  }

  /**
   * Collects all distinct variable names (system variables and item codes) referenced by {@code
   * set}.
   */
  public static Set<String> referencedVariables(ValidatedFormulaSet set) {
    Set<String> refs = new LinkedHashSet<>();
    for (ValidatedItem item : set.items()) {
      List<VariableNode> nodes = new ArrayList<>();
      collectVariables(item.ast(), nodes);
      for (VariableNode node : nodes) {
        refs.add(node.name());
      }
    }
    return Set.copyOf(refs);
  }

  private static void collectVariables(FormulaNode node, List<VariableNode> out) {
    switch (node) {
      case VariableNode v -> out.add(v);
      case UnaryNegNode n -> collectVariables(n.operand(), out);
      case BinaryNode b -> {
        collectVariables(b.left(), out);
        collectVariables(b.right(), out);
      }
      case CompareNode c -> {
        collectVariables(c.left(), out);
        collectVariables(c.right(), out);
      }
      case LogicalNode l -> {
        collectVariables(l.left(), out);
        collectVariables(l.right(), out);
      }
      case CallNode call -> call.args().forEach(arg -> collectVariables(arg, out));
      case FormulaNode.NumberNode ignored -> {
        // literal leaf
      }
    }
  }

  private static void detectCycleDfs(
      List<ValidatedItem> items, Map<String, Set<String>> depsByItem) {
    Map<String, Integer> color = new HashMap<>(); // 0=unvisited, 1=visiting, 2=visited
    Deque<String> stack = new ArrayDeque<>();
    for (ValidatedItem item : items) {
      if (color.getOrDefault(item.code(), 0) == 0) {
        dfsVisit(item.code(), depsByItem, color, stack);
      }
    }
  }

  private static void dfsVisit(
      String code,
      Map<String, Set<String>> depsByItem,
      Map<String, Integer> color,
      Deque<String> stack) {
    color.put(code, 1);
    stack.push(code);
    for (String dep : depsByItem.getOrDefault(code, Set.of())) {
      int depColor = color.getOrDefault(dep, 0);
      if (depColor == 1) {
        List<String> cycle = extractCycle(stack, dep);
        throw new BusinessException(
            PayrollErrorCode.FORMULA_CYCLE,
            "Circular reference between formula items: " + String.join(" -> ", cycle),
            Map.of("cycle", cycle));
      }
      if (depColor == 0) {
        dfsVisit(dep, depsByItem, color, stack);
      }
    }
    stack.pop();
    color.put(code, 2);
  }

  private static List<String> extractCycle(Deque<String> stack, String target) {
    List<String> path = new ArrayList<>();
    path.add(target);
    for (String node : stack) {
      path.add(node);
      if (node.equals(target)) {
        break;
      }
    }
    return path.reversed();
  }

  private static List<String> topologicalOrderKahn(
      List<ValidatedItem> items, Map<String, Set<String>> depsByItem) {
    Map<String, Integer> orderRank = new HashMap<>();
    Map<String, Integer> inDegree = new HashMap<>();
    Map<String, List<String>> dependents = new HashMap<>();
    for (ValidatedItem item : items) {
      orderRank.put(item.code(), item.displayOrder());
      inDegree.put(item.code(), depsByItem.get(item.code()).size());
      dependents.put(item.code(), new ArrayList<>());
    }
    depsByItem.forEach((item, deps) -> deps.forEach(dep -> dependents.get(dep).add(item)));
    PriorityQueue<String> queue =
        new PriorityQueue<>(
            Comparator.<String>comparingInt(orderRank::get)
                .thenComparing(Comparator.naturalOrder()));
    inDegree.forEach((code, deg) -> {
      if (deg == 0) {
        queue.add(code);
      }
    });
    List<String> order = new ArrayList<>(items.size());
    while (!queue.isEmpty()) {
      String next = queue.poll();
      order.add(next);
      for (String dependent : dependents.get(next)) {
        int deg = inDegree.merge(dependent, -1, Integer::sum);
        if (deg == 0) {
          queue.add(dependent);
        }
      }
    }
    return List.copyOf(order);
  }
}
