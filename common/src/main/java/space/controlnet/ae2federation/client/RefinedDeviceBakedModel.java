package space.controlnet.ae2federation.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.BlockModelRotation;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.QuadTransformers;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;
import space.controlnet.ae2federation.power.BeamConverterBlock;
import space.controlnet.ae2federation.power.PowerRegistration;
import space.controlnet.ae2federation.quantum.QuantumRegistration;
import space.controlnet.ae2federation.router.RouterBlock;

/** Formed Beam Converter and Quantum Cube members draw their slice of a Blockbench model, chosen by position. */
public final class RefinedDeviceBakedModel extends BakedModelWrapper<BakedModel> {
    private static final Direction[] SIDES={null,Direction.DOWN,Direction.UP,Direction.NORTH,Direction.SOUTH,
            Direction.WEST,Direction.EAST};
    /** Set on a 2x2x3 converter member: its blockstate picks its slice of the artist's model. */
    private static final ModelProperty<Boolean> PIXEL=new ModelProperty<>();
    /** Set on a 3x3x4 converter member: its slice of the artist's model, which no blockstate can pick. */
    private static final ModelProperty<Slice> SLICE=new ModelProperty<>();
    /** A 3x3x4 member: its facing and its slice, across the front (x, y) and from the rear layer (layer). */
    private record Slice(Direction facing, int x, int y, int layer) { }
    /** The 3x3x4 converter's slices, block/beam_converter_huge_{x}{y}{layer}, by {@link #sliceIndex}. */
    private static final List<ModelResourceLocation> HUGE_SLICES=hugeSlices();
    /** Set on a Quantum Cube member: the body's edge and the member's offset from the body's lowest block. */
    private static final ModelProperty<Cube> CUBE=new ModelProperty<>();
    private record Cube(int edge, int x, int y, int z) { }
    /** The Quantum Cube's slices, block/quantum_cube_{edge}_{x}{y}{z}. */
    private static final Map<Cube,ModelResourceLocation> CUBE_SLICES=cubeSlices();
    /** The Quantum Cube core's layers, drawn by {@link RefinedDeviceRenderer}: still, turning, turning back. */
    public static final List<ModelResourceLocation> CORE=List.of(core("centre"),core("outer"),core("inner"));
    private final Shapes shapes;
    private RefinedDeviceBakedModel(BakedModel base,Shapes shapes) { super(base); this.shapes=shapes; }

    private static List<ModelResourceLocation> hugeSlices() {
        var result=new ArrayList<ModelResourceLocation>();
        for (int x=0;x<3;x++) for (int y=0;y<3;y++) for (int layer=0;layer<4;layer++) {
            result.add(ModelResourceLocation.standalone(id("block/beam_converter_huge_"+x+y+layer)));
        }
        return List.copyOf(result);
    }
    private static Map<Cube,ModelResourceLocation> cubeSlices() {
        var result=new HashMap<Cube,ModelResourceLocation>();
        for (int edge=3;edge<=5;edge++) for (int x=0;x<edge;x++) for (int y=0;y<edge;y++) for (int z=0;z<edge;z++) {
            result.put(new Cube(edge,x,y,z),ModelResourceLocation.standalone(
                    id("block/quantum_cube_"+edge+"_"+x+y+z)));
        }
        return Map.copyOf(result);
    }
    private static ModelResourceLocation core(String layer) {
        return ModelResourceLocation.standalone(id("block/quantum_cube_core_"+layer));
    }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("ae2federation",path); }
    private static int sliceIndex(int x,int y,int layer) { return (x*3+y)*4+layer; }
    public static void registerSlices(ModelEvent.RegisterAdditional event) {
        HUGE_SLICES.forEach(event::register);
        CUBE_SLICES.values().forEach(event::register);
        CORE.forEach(event::register);
    }
    public static void bake(ModelEvent.ModifyBakingResult event) {
        wrap(event,PowerRegistration.BEAM_CONVERTER.get(),HUGE_SLICES.stream().map(event.getModels()::get).toList(),Map.of());
        var cubes=new HashMap<Cube,BakedModel>();
        CUBE_SLICES.forEach((cube,id) -> cubes.put(cube,event.getModels().get(id)));
        wrap(event,QuantumRegistration.QUANTUM_CUBE.get(),List.of(),cubes);
    }
    /** {@code slices} is empty for the Quantum Cube and {@code cubes} for the Beam Converter. */
    private static void wrap(ModelEvent.ModifyBakingResult event,Block block,List<BakedModel> slices,Map<Cube,BakedModel> cubes) {
        var shapes=new Shapes(slices,cubes);
        for (var state:block.getStateDefinition().getPossibleStates()) {
            if (!RouterBlock.formed(state)) continue;
            var key=BlockModelShaper.stateToModelLocation(state);
            var base=event.getModels().get(key);
            if (base!=null) event.getModels().put(key,new RefinedDeviceBakedModel(base,shapes));
        }
    }
    /** A 1x1x2 member connects only along its facing; its blockstate picks the artist's converter or head. */
    private boolean pixelMember(BlockState state) {
        if (!shapes.converter() || state==null) return false;
        var facing=state.getValue(BeamConverterBlock.FACING);
        int connections=RouterBlock.connections(state);
        return connections==1<<facing.get3DDataValue() || connections==1<<facing.getOpposite().get3DDataValue();
    }
    @Override
    public ModelData getModelData(BlockAndTintGetter level,BlockPos pos,BlockState state,ModelData data) {
        if (pixelMember(state)) return super.getModelData(level,pos,state,data);
        var body=RefinedDeviceBody.find(level,pos,state);
        if (body==null) return ModelData.EMPTY;
        // A 3x3x4 corner has the same connections as a 2x2x3 member, so only the body tells them apart.
        if (shapes.converter()) {
            if (body.section()==2) return ModelData.builder().with(PIXEL,true).build();
            var rotation=rotation(body.facing()).getRotation();
            double dx=pos.getX()+.5-body.centre(Direction.Axis.X),dy=pos.getY()+.5-body.centre(Direction.Axis.Y),
                    dz=pos.getZ()+.5-body.centre(Direction.Axis.Z);
            var across=rotation.rotateTransform(Direction.EAST);
            var up=rotation.rotateTransform(Direction.UP);
            var front=rotation.rotateTransform(Direction.SOUTH);
            return ModelData.builder().with(SLICE,new Slice(body.facing(),(int)Math.round(along(across,dx,dy,dz)+1),
                    (int)Math.round(along(up,dx,dy,dz)+1),(int)Math.round(along(front,dx,dy,dz)+1.5))).build();
        }
        return ModelData.builder().with(CUBE,new Cube(body.section()+2,pos.getX()-body.min().getX(),
                pos.getY()-body.min().getY(),pos.getZ()-body.min().getZ())).build();
    }
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state,@Nullable Direction side,RandomSource random) {
        return getQuads(state,side,random,ModelData.EMPTY,null);
    }
    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state,@Nullable Direction side,RandomSource random,
            ModelData data,@Nullable RenderType renderType) {
        if (state==null || !RouterBlock.formed(state) || pixelMember(state) || Boolean.TRUE.equals(data.get(PIXEL))) {
            return super.getQuads(state,side,random,data,renderType);
        }
        if (side!=null) return List.of();
        var slice=data.get(SLICE);
        if (slice!=null) return shapes.slices.computeIfAbsent(slice,shapes::slice);
        var cube=data.get(CUBE);
        if (cube!=null) return shapes.cubes.computeIfAbsent(cube,shapes::cube);
        return List.of();
    }
    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state,RandomSource random,ModelData data) {
        return ChunkRenderTypeSet.of(RenderType.cutout());
    }
    @Override public boolean useAmbientOcclusion() { return false; }

    private static double along(Direction direction,double dx,double dy,double dz) {
        return dx*direction.getStepX()+dy*direction.getStepY()+dz*direction.getStepZ();
    }
    /** The blockstate rotation of a converter facing; the exported models face south. */
    private static BlockModelRotation rotation(Direction facing) {
        return switch (facing) {
            case SOUTH -> BlockModelRotation.X0_Y0;
            case WEST -> BlockModelRotation.X0_Y90;
            case NORTH -> BlockModelRotation.X0_Y180;
            case EAST -> BlockModelRotation.X0_Y270;
            case UP -> BlockModelRotation.X90_Y0;
            case DOWN -> BlockModelRotation.X270_Y0;
        };
    }

    private static final class Shapes {
        private final List<BakedModel> sliceModels;
        private final Map<Cube,BakedModel> cubeModels;
        private final Map<Cube,List<BakedQuad>> cubes=new ConcurrentHashMap<>();
        private final Map<Slice,List<BakedQuad>> slices=new ConcurrentHashMap<>();
        Shapes(List<BakedModel> sliceModels,Map<Cube,BakedModel> cubeModels) {
            this.sliceModels=sliceModels; this.cubeModels=cubeModels;
        }
        List<BakedQuad> cube(Cube key) {
            var model=cubeModels.get(key);
            if (model==null) return List.of();
            var random=RandomSource.create(42L);
            var result=new ArrayList<BakedQuad>();
            for (var side:SIDES) result.addAll(model.getQuads(null,side,random,ModelData.EMPTY,null));
            return List.copyOf(result);
        }
        boolean converter() { return !sliceModels.isEmpty(); }
        /** The slice's quads turned to the body's facing, the way a blockstate rotation turns them. */
        List<BakedQuad> slice(Slice key) {
            var model=sliceModels.get(sliceIndex(key.x,key.y,key.layer));
            var rotation=rotation(key.facing).getRotation();
            var turn=QuadTransformers.applying(rotation.blockCenterToCorner());
            var random=RandomSource.create(42L);
            var result=new ArrayList<BakedQuad>();
            for (var side:SIDES) {
                for (var quad:model.getQuads(null,side,random,ModelData.EMPTY,null)) {
                    var turned=turn.process(quad);
                    result.add(new BakedQuad(turned.getVertices(),turned.getTintIndex(),
                            rotation.rotateTransform(quad.getDirection()),turned.getSprite(),turned.isShade(),
                            turned.hasAmbientOcclusion()));
                }
            }
            return List.copyOf(result);
        }
    }
}
