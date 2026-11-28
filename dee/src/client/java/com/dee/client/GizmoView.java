package com.dee.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 기즈모가 쓰는 카메라 정보와 화면 투영. 시선(eye, dir)과 화면 기준축(right, up), 세로 FOV 의 tan 값, GUI 크기를 담는다.
 */
record GizmoView(Vec3 eye, Vec3 dir, Vec3 right, Vec3 up, double tanHalf, int w, int h) {
    /** 이 거리(블록)보다 가까운 점은 화면에 그리지 않는다. */
    static final double NEAR = 0.05;

    static GizmoView of(Minecraft client, Player player, float partial) {
        Vec3 eye = player.getEyePosition(partial);
        Vec3 dir = player.getViewVector(partial).normalize();
        double yaw = Math.toRadians(player.getViewYRot(partial));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = right.cross(dir);
        // 설정의 FOV(세로). 달리기/비행으로 바뀌는 FOV 효과는 반영하지 않는다.
        double fov = client.options.fov().get();
        int w = client.getWindow().getGuiScaledWidth();
        int h = client.getWindow().getGuiScaledHeight();
        return new GizmoView(eye, dir, right, up, Math.tan(Math.toRadians(fov) / 2.0), w, h);
    }

    /** 화면 좌표 {x, y}. 카메라 뒤면 null. */
    double[] project(Vec3 p) {
        Vec3 rel = p.subtract(eye);
        double z = rel.dot(dir);
        if (z < NEAR) return null;
        double k = (h / 2.0) / (z * tanHalf);
        return new double[]{w / 2.0 + rel.dot(right) * k, h / 2.0 - rel.dot(up) * k};
    }

    double depth(Vec3 p) {
        return p.subtract(eye).dot(dir);
    }
}
