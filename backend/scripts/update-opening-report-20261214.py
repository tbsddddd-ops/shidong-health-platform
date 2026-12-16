import argparse
import os
from pathlib import Path

from docx import Document
from docx.text.paragraph import Paragraph


def set_text(paragraph: Paragraph, text: str) -> None:
    if not paragraph.runs:
        paragraph.add_run(text)
        return
    paragraph.runs[0].text = text
    for run in paragraph.runs[1:]:
        run._element.getparent().remove(run._element)


def replace_by_prefix(paragraphs, prefix: str, text: str) -> None:
    for paragraph in paragraphs:
        if paragraph.text.strip().startswith(prefix):
            set_text(paragraph, text)
            return
    raise ValueError(f"未找到目标段落：{prefix}")


def replace_text(paragraphs, old: str, new: str) -> None:
    for paragraph in paragraphs:
        if old in paragraph.text:
            set_text(paragraph, paragraph.text.replace(old, new))


def main(source: Path, output: Path) -> None:
    document = Document(source)
    content = document.tables[0].rows[5].cells[0].paragraphs

    replace_by_prefix(
        content,
        "本课题旨在设计并实现",
        "本课题旨在设计并实现一套基于SpringBoot的健康饮食与健身管理平台，该平台采用“微信小程序用户端 + PC管理后台”的双端形态，以《中国居民膳食指南》为核心营养理论依据[1]，以菜品营养知识库为检索基础，融合协同过滤推荐算法、营养学规则引擎与受限大语言模型生成能力[4][5][6]，实现饮食记录与营养分析、目标化运动方案、运动打卡、个性化饮食推荐和社区互动等核心功能；通过分层架构与统一鉴权实现业务模块解耦，保障系统的可维护性、可扩展性与推荐结果可验证性，最终形成一套功能完整、运行稳定、具备实际应用价值的健康管理系统原型。"
    )
    replace_by_prefix(
        content,
        "需求分析：",
        "需求分析：明确普通用户、管理员两类角色的功能需求与非功能需求，并划分两类角色对应的终端形态：普通用户通过微信小程序使用，管理员通过PC端管理后台使用；按用户中心、饮食管理、健身管理、推荐引擎、社区互动五大业务域梳理核心流程，管理端功能不单独划分业务域，其接口按管理对象复用对应业务域的服务；采用分层架构思想划分业务边界，明确各业务域的职责与协作关系，为模块化设计与功能实现提供结构化依据。"
    )
    replace_by_prefix(
        content,
        "在代码组织上",
        "在代码组织上，采用垂直模块化分包结构，按用户、饮食、健身、推荐、社区五大业务域划分独立模块，每个模块内部分层为controller、service、mapper、entity，保障代码的高内聚与低耦合。管理端不承担用户端业务，仅承担用户账号管理和社区内容审核，通过角色鉴权限制访问范围。数据库设计遵循极简冗余原则，规划用户表、饮食记录表、食物字典表、健身记录表、运动字典表和社区动态表共6张核心数据表；社区动态的评论以JSON数组存储。可变结构数据以JSON列承载，饮食记录与健身记录按用户编号和记录日期建立复合索引，食物、运动与社区数据按业务状态建立索引，在保持结构简单的同时满足高频查询需求。"
    )
    replace_by_prefix(
        content,
        "健身管理模块：",
        "健身管理模块：实现健身计划制定、运动打卡记录、运动消耗自动核算等功能，支持不同运动类型与强度的热量消耗计算[5]。系统根据增肌、减脂、维持目标，结合活动水平、近期恢复评分和连续疲惫状态生成每周运动方案预览，用户确认后写入健身计划。模块同时记录自觉运动强度评分（1-5级）、肌肉酸痛程度（1-5级）、睡眠时长和情绪标签；当连续3天出现疲惫标签时，系统将下周训练强度下调1级并增加主动恢复日，降低过度训练风险。"
    )
    replace_by_prefix(
        content,
        "个性化推荐模块：",
        "个性化推荐模块：构建覆盖菜品、食材、宏量与微量营养素、口味、菜系、适宜健身目标和膳食指南区间的营养知识库，经切分与TF-IDF词项向量化后建立常驻内存检索索引[4][5][6]；以饮食记录构建用户-食物行为向量，通过协同过滤生成候选食谱，无行为数据时回退至口味偏好与健身目标；由营养规则引擎完成区间校验、候选降权与替换。在此基础上，系统将规则筛选后的安全候选按餐次槽位提供给大语言模型，模型仅在候选中完成选菜与排序并生成可溯源解释，不得新增菜品或计算克数；服务端随后复核槽位归属、全天不重复、食材克数和营养区间，模型不可用、超时或输出非法时整单回退确定性方案[6][10][11]。系统还提供睡眠-营养-疲劳三角关联和连续14天平台期检测。"
    )
    replace_by_prefix(
        content,
        "用户模块：",
        "用户模块：实现用户注册登录、个人信息与体征管理、健康数据看板、社区动态发布与评论等功能。看板通过ec-canvas渲染ECharts图表，展示热量趋势、营养素构成、体重变化、训练负荷与恢复评分等多维数据；社区动态经审核后公开展示。"
    )
    replace_by_prefix(
        content,
        "后台管理模块",
        "后台管理模块（管理端职能，不新增业务域）：在PC端面向管理员提供用户账号查询、启用停用管理，以及社区动态筛选与内容审核，支撑平台对用户账号和公开内容的统一管理。"
    )
    replace_by_prefix(
        content,
        "系统测试与演示验证：",
        "系统测试与演示验证：对各功能模块开展单元测试、MockMvc接口测试、真实MySQL集成测试与基础性能测试；建立固定匿名离线评测集，其中饮食推荐240例、运动方案120例，分别按案例正确率不低于99%、安全硬约束错误为0进行门禁，并记录P@5、R@5、F1@5与NDCG@5作为排序辅助指标。面向小程序端开展微信开发者工具模拟器测试与真机调试，验证页面适配与接口连通性；最终输出本地运行说明、演示脚本与用户操作手册，不涉及公网部署与上线。"
    )
    replace_by_prefix(
        content,
        "模型设计法：",
        "模型设计法：采用分层架构设计方法完成系统模块划分与整体架构设计[2]；针对推荐算法，构建“协同过滤候选生成 + 知识库检索增强 + 营养规则校验 + 受限大模型选菜排序”的混合推荐模型，使用固定匿名金标准集开展对照评测，在保证过敏、忌口与营养硬约束的前提下验证算法有效性[4][5][6]。"
    )
    replace_by_prefix(
        content,
        "测试优化阶段：",
        "测试优化阶段：开展功能测试、接口契约测试、真实数据库集成测试、小程序兼容性测试和基础性能测试，完成饮食240例、运动120例离线评测与36例人工抽查，修复系统缺陷并验证核心接口P95响应时间，完善两端数据展示与交互。"
    )
    replace_by_prefix(
        content,
        "1.技术可行性：",
        "1.技术可行性：SpringBoot、MyBatis-Plus、微信小程序和Vue.js + ElementUI均为成熟技术栈[2][7][16]；系统以确定性算法与营养规则引擎约束完整方案，大语言模型只在安全候选中选菜排序和生成解释，非法输出可整单回退，因此生成式能力不会绕过过敏、忌口和营养安全边界[15]。固定匿名评测集、MockMvc、真实数据库集成测试和P95性能门禁可覆盖主要功能与质量属性，技术实施路径可控。"
    )
    replace_text(
        content,
        "集饮食记录、营养分析、健身管理、个性化推荐于一体的综合管理平台",
        "集饮食记录、营养分析、健身管理、个性化推荐、社区互动于一体的综合管理平台"
    )
    replace_text(
        content,
        "管理端承担用户账号管理职能，为平台提供统一的账号管理入口",
        "管理端承担用户账号与社区内容管理职能，为平台提供统一的账号和公开内容管理入口"
    )

    document.save(output)
    print(output)
    print(f"paragraphs={len(content)}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="根据 2026-12-14 技术口径更新外部开题报告副本")
    parser.add_argument("--source", default=os.environ.get("OPENING_REPORT_SOURCE", ""), help="原开题报告 .docx 路径")
    parser.add_argument("--output", default=os.environ.get("OPENING_REPORT_OUTPUT", ""), help="输出 .docx 路径")
    args = parser.parse_args()
    if not args.source or not args.output:
        parser.error("请通过 --source/--output 或 OPENING_REPORT_SOURCE/OPENING_REPORT_OUTPUT 指定外部论文路径")
    main(Path(args.source), Path(args.output))
