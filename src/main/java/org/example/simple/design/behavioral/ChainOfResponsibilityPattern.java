package org.example.simple.design.behavioral;

/**
 * 责任链模式（行为型）。
 *
 * <p>要解决的问题：报销入口硬编码每级审批额度，新增审批层级时必须重写整个判断流程。
 * <p>设计目的：按报销额度逐级审批。
 * <p>角色与协作：Approver 只判断自身权限，超出额度才转给后继，链尾明确拒绝无人能处理的请求。
 * <p>适用场景与取舍：适合职责有序且首个匹配者即可处理的场景。链的组装顺序会影响最终审批人。
 */
public final class ChainOfResponsibilityPattern {
    // 示例入口只负责组装各角色，无需创建外层对象。
    private ChainOfResponsibilityPattern() {
    }

    /** 单个审批节点，拥有独立额度和可选后继。 */
    static final class Approver {
        // 回执中显示的审批角色。
        private final String role;

        // 含边界的最高审批金额，单位为元。
        private final int limit;

        // 额度不足时的下一审批人，链尾为 null。
        private final Approver next;

        // 从链尾向前组装，后继在构建后保持不变。
        Approver(String role, int limit, Approver next) {
            this.role = role;
            this.limit = limit;
            this.next = next;
        }

        // 返回首个有权审批的角色，负金额非法，超出全链额度则拒绝。
        String approve(int amount) {
            if (amount < 0) {
                throw new IllegalArgumentException("报销金额不能为负数");
            }
            if (amount <= limit) {
                // 命中后立即返回，避免同一请求被重复审批。
                return role;
            }
            return next == null ? "拒绝" : next.approve(amount);
        }
    }

    /**
     * 演示责任链模式，输出实际操作结果。
     *
     * @param args 命令行参数，本示例无需传参
     */
    public static void main(String[] args) {
        Approver leader = new Approver("组长", 500, new Approver("经理", 2000, null));
        for (int amount : new int[]{500, 800, 3000}) {
            System.out.println(amount + " 元：" + leader.approve(amount));
        }
    }
}
