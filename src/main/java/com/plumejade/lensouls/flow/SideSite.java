package com.plumejade.lensouls.flow;

import com.plumejade.lensouls.item.ModItems;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** Local coordinates in the unrotated NBT. The door always faces north. */
public enum SideSite {
    POST("a.post","ncorp_post",9,9,0,
            p(3.5,2.44,2.17), p(5.76,2.48,5.5), p(3.5,2.12,6.32)),
    ARCHIVE("a.archive","ncorp_archive",11,11,5,
            p(8.5,2.06,6.5), p(2.76,2.43,7.56), p(7.5,2.84,9.18)),
    FIELD("a.field","ncorp_field",13,13,0,
            p(6.5,3.46,3.83), p(8.5,1.14,7.5), p(9.46,1.68,4.74)),
    SHELTER("b.shelter","feast_shelter",13,11,0,
            p(5.24,1.57,3.5), p(6.5,2.72,8.94), p(9.5,1.42,8.16)),
    SHOP("b.shop","negative_shop",13,13,0,
            p(3.5,3.53,.79), p(6.5,2.12,10.64), p(10.8,2.63,7.48)),
    TEMPLE("b.temple","darkforce_temple",15,15,0,
            p(6.55,3.12,2.76), p(7.5,6.12,6.5), p(7.5,5.56,11.5));

    public final String node, name;
    public final int width, depth, buried;
    public final Vec3[] points;

    SideSite(String node, String name, int width, int depth, int buried, Vec3... points) {
        this.node=node;
        this.name=name;
        this.width=width;
        this.depth=depth;
        this.buried=buried;
        this.points=points;
    }

    private static Vec3 p(double x,double y,double z) { return new Vec3(x,y,z); }
    public ResourceLocation id() { return ResourceLocation.fromNamespaceAndPath("lensouls",name); }
    public String start() { return node.charAt(0) + ".start"; }
    public boolean first() { return this==POST || this==SHELTER; }
    public String permission() { return first() ? start() : node+".access"; }
    public boolean allowed(ServerPlayer player) { return FlowProgress.hasNode(player,permission()); }
    public boolean mirror(int i) { return (this==SHOP || this==TEMPLE) && i>0; }
    public String key() { return "site.lensouls."+name; }

    public Item ticket() {
        return switch (this) {
            case POST -> ModItems.NCORP_DOSSIER.get();
            case ARCHIVE -> ModItems.NCORP_ARCHIVE_KEYCARD.get();
            case FIELD -> ModItems.NCORP_DISPATCH_ORDER.get();
            case SHELTER -> ModItems.FEAST_FLYER.get();
            case SHOP -> ModItems.FEAST_PAWN_RECEIPT.get();
            case TEMPLE -> ModItems.INVERTED_TEMPLE_FILM.get();
        };
    }

    public Vec3 world(Vec3 origin, Rotation turn, Vec3 local) {
        Vec3 c=p(width*.5,0,depth*.5);
        Vec3 offset=local.subtract(c);
        return origin.add(c).add(switch (turn) {
            case NONE -> offset;
            case CLOCKWISE_90 -> p(-offset.z,offset.y,offset.x);
            case CLOCKWISE_180 -> p(-offset.x,offset.y,-offset.z);
            case COUNTERCLOCKWISE_90 -> p(offset.z,offset.y,-offset.x);
        });
    }
}
