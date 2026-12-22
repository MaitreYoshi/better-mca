package com.maitreyoshi.mcavie.mixin;

import com.maitreyoshi.mcavie.calendar.WorldCalendar;
import com.maitreyoshi.mcavie.life.LifeRegistry;
import com.maitreyoshi.mcavie.life.TombstoneDetails;
import net.conczin.mca.block.TombstoneBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import org.jetbrains.annotations.Nullable;
import net.conczin.mca.util.localization.FlowingText;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;
import java.util.function.Function;

@Mixin(TombstoneBlock.Data.class)
public abstract class TombstoneDataMixin implements TombstoneDetails.Holder {
    @Unique
    private static final String KEY = "mca_surnames:life_years";

    @Unique
    @Nullable
    private String mcavie$years;

    @Unique
    @Nullable
    private TombstoneDetails mcavie$details;

    @Unique
    private int mcavie$nameStartYear;

    @Unique
    private static final String TITLE_KEY = "better_mca:vault_title";

    @Unique
    private static final String OWNER_KEY = "better_mca:vault_owner";

    @Unique
    @Nullable
    private String mcavie$vaultTitle;

    @Unique
    @Nullable
    private java.util.UUID mcavie$vaultOwner;

    @Unique
    private static final String EPITAPH_KEY = "better_mca:epitaph";

    @Unique
    @Nullable
    private String mcavie$epitaph;

    @Override
    public String mcavie$epitaph() {
        return mcavie$epitaph == null ? "" : mcavie$epitaph;
    }

    @Override
    public void mcavie$setEpitaph(@Nullable String epitaph) {
        mcavie$epitaph = epitaph == null || epitaph.isBlank() ? null : epitaph;
    }

    @Shadow(remap = false)
    private FlowingText computedName;

    @Override
    @Nullable
    public String mcavie$vaultTitle() {
        return mcavie$vaultTitle;
    }

    @Override
    public void mcavie$setVaultTitle(@Nullable String title) {
        mcavie$vaultTitle = title;
    }

    @Override
    @Nullable
    public java.util.UUID mcavie$vaultOwner() {
        return mcavie$vaultOwner;
    }

    @Override
    public void mcavie$setVaultOwner(@Nullable java.util.UUID owner) {
        mcavie$vaultOwner = owner;
    }

    @Shadow(remap = false)
    public abstract Optional<Text> getEntityName();

    @Inject(method = "setEntity", at = @At("HEAD"), remap = false)
    private void mcavie$recordDates(@Nullable Entity entity, CallbackInfo ci) {
        mcavie$epitaph = null;
        mcavie$years = null;
        mcavie$details = null;
        net.minecraft.block.entity.BlockEntity self = (net.minecraft.block.entity.BlockEntity) (Object) this;
        if (self.getWorld() instanceof ServerWorld here) {
            com.maitreyoshi.mcavie.life.TombReservations.buried(here, self.getPos(), entity == null ? null : entity.getUuid());
        }
        if (entity == null || !(entity.getWorld() instanceof ServerWorld world)) {
            return;
        }
        LifeRegistry registry = LifeRegistry.get(world.getServer());
        Long birth = registry.getBirthDay(entity.getUuid());
        Long death = registry.getDeathDay(entity.getUuid());
        if (death == null) {
            death = WorldCalendar.now(world).dayIndex();
            if (birth != null) {
                registry.recordDeath(entity.getUuid(), death, WorldCalendar.exactCalendarDay(world));
            }
        }
        mcavie$details = TombstoneDetails.of(entity, world, birth, death);
        if (birth == null) {
            return;
        }
        mcavie$years = mcavie$format(WorldCalendar.displayYearOfDay(birth), WorldCalendar.displayYearOfDay(death));
    }

    @Override
    @Nullable
    public TombstoneDetails mcavie$details() {
        return mcavie$details;
    }

    @Override
    public void mcavie$setDetails(TombstoneDetails details, @Nullable String years) {
        mcavie$details = details;
        mcavie$years = years;
        computedName = null;
    }

    @Unique
    @Nullable
    private String mcavie$shownYears() {
        TombstoneDetails d = mcavie$details;
        if (mcavie$years == null || d == null || d.birth() == null) {
            return mcavie$years;
        }
        return mcavie$format(
                d.exactBirth() != null ? WorldCalendar.displayYearOfCalendarDay(d.exactBirth()) : WorldCalendar.displayYearOfDay(d.birth()),
                d.exactDeath() != null ? WorldCalendar.displayYearOfCalendarDay(d.exactDeath()) : WorldCalendar.displayYearOfDay(d.death()));
    }

    @Unique
    private static String mcavie$format(int birthYear, int deathYear) {
        String separator = birthYear < 0 || deathYear < 0 ? " - " : "-";
        return "(" + birthYear + separator + deathYear + ")";
    }

    @Inject(method = "getEntityName", at = @At("RETURN"), cancellable = true, remap = false)
    private void mcavie$appendDates(CallbackInfoReturnable<Optional<Text>> cir) {
        if (mcavie$years != null) {
            String years = mcavie$shownYears();
            cir.setReturnValue(cir.getReturnValue().map(name -> Text.literal(name.getString() + " " + years)));
        }
    }

    @Inject(method = "getOrCreateEntityName", at = @At("HEAD"), cancellable = true, remap = false)
    private void mcavie$datesOnOwnLine(Function<Text, FlowingText> factory, CallbackInfoReturnable<FlowingText> cir) {
        if (mcavie$years != null && mcavie$nameStartYear != WorldCalendar.startYear()) {
            mcavie$nameStartYear = WorldCalendar.startYear();
            computedName = null;
        }
        if (computedName == null && mcavie$years != null) {
            String years = mcavie$shownYears();
            String name = getEntityName().map(Text::getString).orElse("");
            if (name.endsWith(" " + years)) {
                name = name.substring(0, name.length() - years.length() - 1);
            }
            computedName = factory.apply(Text.literal(name + "\n" + years));
        }
        if (computedName != null) {
            cir.setReturnValue(computedName);
        }
    }

    @Inject(method = "writeNbt", at = @At("TAIL"))
    private void mcavie$writeDates(NbtCompound nbt, CallbackInfo ci) {
        if (mcavie$years != null) {
            nbt.putString(KEY, mcavie$years);
        }
        if (mcavie$details != null) {
            mcavie$details.write(nbt);
        }
        if (mcavie$vaultTitle != null) {
            nbt.putString(TITLE_KEY, mcavie$vaultTitle);
        }
        if (mcavie$vaultOwner != null) {
            nbt.putUuid(OWNER_KEY, mcavie$vaultOwner);
        }
        if (mcavie$epitaph != null) {
            nbt.putString(EPITAPH_KEY, mcavie$epitaph);
        }
    }

    @Inject(method = "writeToStack", at = @At("TAIL"), remap = false)
    private void mcavie$writeDatesToStack(ItemStack stack, CallbackInfo ci) {
        NbtCompound data = stack.getSubNbt("entityData");
        if (mcavie$years != null && data != null) {
            data.putString(KEY, mcavie$years);
        }
        if (mcavie$details != null && data != null) {
            mcavie$details.write(data);
        }
        if (mcavie$epitaph != null && data != null) {
            data.putString(EPITAPH_KEY, mcavie$epitaph);
        }
    }

    @Inject(method = "readFromStack", at = @At("TAIL"), remap = false)
    private void mcavie$readDatesFromStack(ItemStack stack, CallbackInfo ci) {
        NbtCompound data = stack == null ? null : stack.getSubNbt("entityData");
        mcavie$years = data != null && data.contains(KEY) ? data.getString(KEY) : null;
        mcavie$details = TombstoneDetails.read(data);
        mcavie$epitaph = data != null && data.contains(EPITAPH_KEY) ? data.getString(EPITAPH_KEY) : null;
        computedName = null;
    }

    @org.spongepowered.asm.mixin.Unique
    @Nullable
    private java.util.UUID mcavie$buried;
    @org.spongepowered.asm.mixin.Unique
    private boolean mcavie$indexed;

    @Inject(method = "tick", at = @At("HEAD"), remap = false)
    private void mcavie$indexGrave(CallbackInfo ci) {
        if (mcavie$indexed) {
            return;
        }
        BlockEntity self = (BlockEntity) (Object) this;
        if (self.getWorld() instanceof ServerWorld world) {
            mcavie$indexed = true;
            if (mcavie$buried != null && ((TombstoneBlock.Data) (Object) this).hasEntity()) {
                com.maitreyoshi.mcavie.life.TombReservations.learn(world, self.getPos(), mcavie$buried);
            }
        }
    }

    @Inject(method = "readNbt", at = @At("TAIL"))
    private void mcavie$readDates(NbtCompound nbt, CallbackInfo ci) {
        NbtCompound entity = nbt.getCompound("entityData");
        mcavie$buried = entity.containsUuid("UUID") ? entity.getUuid("UUID") : null;
        mcavie$indexed = false;
        mcavie$years = nbt.contains(KEY) ? nbt.getString(KEY) : null;
        TombstoneDetails previous = mcavie$details;
        mcavie$details = TombstoneDetails.read(nbt);
        mcavie$vaultTitle = nbt.contains(TITLE_KEY) ? nbt.getString(TITLE_KEY) : null;
        mcavie$vaultOwner = nbt.containsUuid(OWNER_KEY) ? nbt.getUuid(OWNER_KEY) : null;
        mcavie$epitaph = nbt.contains(EPITAPH_KEY) ? nbt.getString(EPITAPH_KEY) : null;
        computedName = null;
        BlockEntity self = (BlockEntity) (Object) this;
        World world = self.getWorld();
        if (world != null && world.isClient && !java.util.Objects.equals(previous, mcavie$details)) {
            world.updateListeners(self.getPos(), self.getCachedState(), self.getCachedState(), 8);
        }
    }
}
