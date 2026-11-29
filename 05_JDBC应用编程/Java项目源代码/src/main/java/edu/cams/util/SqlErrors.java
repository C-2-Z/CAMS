package edu.cams.util;

import java.sql.SQLException;

public final class SqlErrors {
    private SqlErrors() { }

    public static String describe(SQLException e) {
        return switch (e.getErrorCode()) {
            case 1062 -> "编号或业务记录重复，请检查学号、课程号、班序号或选课记录。";
            case 1451 -> "该记录仍被其他数据引用，不能删除或修改其编号。";
            case 1452 -> "关联的学生、教师、课程或教学班不存在。";
            case 3819, 1048, 1264, 1406 -> "数据不符合数据库约束，请检查必填字段、长度及取值范围。";
            case 1205, 1213 -> "操作发生锁等待超时或死锁，本次事务已撤销，请重试。";
            case 1045 -> "数据库认证失败，请检查账号、密码及该账号的主机授权。";
            case 1044, 1142, 1143 -> "数据库账号权限不足，请联系数据库管理员。";
            case 1049 -> "目标数据库不存在，请先初始化数据库并检查连接配置。";
            case 1146, 1054 -> "表或字段不存在，请按本项目 SQL 脚本初始化目标数据库。";
            default -> e.getSQLState() != null && e.getSQLState().startsWith("08")
                    ? "数据库连接中断或无法建立，请检查地址、端口、网络和 TLS 配置。"
                    : "数据库操作失败，请检查配置及数据库状态。（SQLState="
                    + safeState(e.getSQLState()) + "，错误码=" + e.getErrorCode() + "）";
        };
    }

    private static String safeState(String state) {
        return state != null && state.matches("[A-Z0-9]{5}") ? state : "未知";
    }
}
