package org.xcore.scene;

/** How a group stands in the scene, as formulas: the groups around it are already worked in. */
record Transform(Expr x, Expr y, Expr scale, Expr rotation, Expr alpha, boolean glowing) {
    static final Transform IDENTITY = new Transform(Expr.ZERO, Expr.ZERO, Expr.ONE, Expr.ZERO, Expr.ONE, false);

    Transform enter(Group group) {
        return new Transform(
                pointX(group.x, group.y), pointY(group.x, group.y),
                scale.times(group.scale), rotation.plus(group.rotation), alpha.times(group.alpha),
                glowing || group.glowing);
    }

    Expr pointX(Expr px, Expr py) {
        if (rotation.equals(Expr.ZERO)) return x.plus(px.times(scale));
        return x.plus(px.times(rotation.cos()).minus(py.times(rotation.sin())).times(scale));
    }

    Expr pointY(Expr px, Expr py) {
        if (rotation.equals(Expr.ZERO)) return y.plus(py.times(scale));
        return y.plus(px.times(rotation.sin()).plus(py.times(rotation.cos())).times(scale));
    }

    static Transform of(Scene scene, Group group) {
        Transform found = find(IDENTITY.enter(scene.root), scene.root, group);
        if (found == null) throw new IllegalArgumentException("The group is not in this scene");
        return found;
    }

    private static Transform find(Transform at, Group from, Group wanted) {
        if (from == wanted) return at;
        for (Node<?> child : from.children) {
            if (child instanceof Group inner) {
                Transform found = find(at.enter(inner), inner, wanted);
                if (found != null) return found;
            }
        }
        return null;
    }
}
