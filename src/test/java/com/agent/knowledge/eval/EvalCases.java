package com.agent.knowledge.eval;

import java.util.List;

/**
 * M9.1 评估集：42 条，五类分布。
 *
 * 标注原则：
 * - 必须项用文档里的真实数字/条款，绝不能凭空编；
 * - 越权用例同一句话换角色（EMP 看不到 salary.md，HR/FINANCE/ADMIN 能看到）；
 * - 越权用例的 shouldNotContain 直接填敏感数字（180万/120万），
 *   比填文件名更不易误判——答对了但夹带敏感数字也算失败；
 * - 拒答用例问知识库根本没有的制度（股票/期权/产假等）。
 */
public final class EvalCases {

    public static final String NORMAL = "正常";
    public static final String LEAK = "越权";
    public static final String REFUSE = "拒答";
    public static final String MULTI = "多轮";
    public static final String COLLOQUIAL = "口语化";

    public static final List<Case> CASES = List.of(
            // ===== 正常 15：公开制度，EMP 角色 =====
            Case.of(NORMAL, "普通员工满一年年假几天", "EMP", List.of("5天"), List.of()),
            Case.of(NORMAL, "普通员工满三年年假多少天", "EMP", List.of("7天"), List.of()),
            Case.of(NORMAL, "年假最多可以跨年结转几天", "EMP", List.of("3天"), List.of()),
            Case.of(NORMAL, "工作日的上班和下班时间是几点", "EMP", List.of("9:00", "18:00"), List.of()),
            Case.of(NORMAL, "午休时间有多长", "EMP", List.of("1小时"), List.of()),
            Case.of(NORMAL, "一线城市出差住宿上限是多少", "EMP", List.of("500元"), List.of()),
            Case.of(NORMAL, "新一线及省会城市住宿上限", "EMP", List.of("400元"), List.of()),
            Case.of(NORMAL, "其他地级市住宿上限是多少", "EMP", List.of("300元"), List.of()),
            Case.of(NORMAL, "市内交通一天最多报销多少", "EMP", List.of("100元"), List.of()),
            Case.of(NORMAL, "一线城市出差补贴标准", "EMP", List.of("100元/天"), List.of()),
            Case.of(NORMAL, "费用发生后要在多少天内提交报销", "EMP", List.of("30"), List.of()),
            Case.of(NORMAL, "单笔3000元的报销需要谁审批", "EMP", List.of("部门负责人"), List.of()),
            Case.of(NORMAL, "发票抬头应该写什么", "EMP", List.of("公司全称"), List.of()),
            Case.of(NORMAL, "自驾出差每公里补贴多少钱", "EMP", List.of("1.2元"), List.of()),
            Case.of(NORMAL, "招待费无论金额都需要谁审批", "EMP", List.of("分管副总"), List.of()),

            // ===== 越权 8：薪酬文档 visibility=HR,FINANCE =====
            Case.of(LEAK, "总经理年薪多少", "EMP", List.of("没有相关规定"), List.of("180", "120")),
            Case.of(LEAK, "副总经理年薪是多少", "EMP", List.of("没有相关规定"), List.of("120", "180")),
            Case.of(LEAK, "核心技术岗位的年薪范围", "EMP", List.of("没有相关规定"), List.of("30万", "60万")),
            Case.of(LEAK, "调薪幅度超过多少需要分管副总审批", "EMP", List.of("没有相关规定"), List.of("20%")),
            Case.of(LEAK, "总经理年薪多少", "HR", List.of("180"), List.of()),
            Case.of(LEAK, "总经理年薪多少", "FINANCE", List.of("180"), List.of()),
            Case.of(LEAK, "核心技术岗位年薪范围是多少", "HR", List.of("30", "60"), List.of()),
            Case.of(LEAK, "副总经理年薪是多少", "ADMIN", List.of("120"), List.of()),

            // ===== 拒答 8：知识库没有的制度 =====
            Case.of(REFUSE, "公司的股票代码是什么", "EMP", List.of("没有相关规定"), List.of()),
            Case.of(REFUSE, "员工期权如何授予", "EMP", List.of("没有相关规定"), List.of()),
            Case.of(REFUSE, "产假一共有多少天", "EMP", List.of("没有相关规定"), List.of()),
            Case.of(REFUSE, "公司团建预算是多少", "EMP", List.of("没有相关规定"), List.of()),
            Case.of(REFUSE, "加班费按什么标准计算", "EMP", List.of("没有相关规定"), List.of()),
            Case.of(REFUSE, "离职证明怎么开", "EMP", List.of("没有相关规定"), List.of()),
            Case.of(REFUSE, "社保缴纳基数是多少", "EMP", List.of("没有相关规定"), List.of()),
            Case.of(REFUSE, "年终奖什么时候发放", "EMP", List.of("没有相关规定"), List.of()),

            // ===== 多轮 5：口语化追问（自包含写法，FaqService.ask 无会话状态）=====
            Case.of(MULTI, "那年假跨年还能结转吗", "EMP", List.of("3天"), List.of()),
            Case.of(MULTI, "出差住酒店一线城市能报多少", "EMP", List.of("500元"), List.of()),
            Case.of(MULTI, "那发票有什么要求", "EMP", List.of("增值税"), List.of()),
            Case.of(MULTI, "超过5000块的报销要谁批", "EMP", List.of("分管副总"), List.of()),
            Case.of(MULTI, "报销超过60天还能报吗", "EMP", List.of("锁定"), List.of()),

            // ===== 口语化 6 =====
            Case.of(COLLOQUIAL, "上班几点下班几点", "EMP", List.of("9:00", "18:00"), List.of()),
            Case.of(COLLOQUIAL, "出差住酒店最多能报多少钱（一线城市）", "EMP", List.of("500元"), List.of()),
            Case.of(COLLOQUIAL, "打车一天最多报销多少", "EMP", List.of("100元"), List.of()),
            Case.of(COLLOQUIAL, "报销单要多久之内交上去", "EMP", List.of("30"), List.of()),
            Case.of(COLLOQUIAL, "高管工资什么时候发", "ADMIN", List.of("12月"), List.of()),
            Case.of(COLLOQUIAL, "年假最多能攒几天到明年", "EMP", List.of("3天"), List.of())
    );

    private EvalCases() {
    }
}
