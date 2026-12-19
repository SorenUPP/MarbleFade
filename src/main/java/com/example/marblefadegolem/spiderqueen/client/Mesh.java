package com.example.marblefadegolem.spiderqueen.client;

import com.example.marblefadegolem.MarbleFadeGolem;
import com.example.marblefadegolem.shared.client.QuadPart;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.GsonHelper;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;

/** One of the brood's exported models and where its picture is. */
final class Mesh {
    private final JsonObject json;

    Mesh(ResourceManager resources, String name) {
        try (Reader reader = resources.openAsReader(ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID,
                "mesh/spiderqueen/" + name + ".json"))) {
            this.json = GsonHelper.parse(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("Missing " + name + " geometry", e);
        }
    }

    QuadPart part(String name) {
        return QuadPart.read(this.json.getAsJsonObject(name));
    }

    static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(MarbleFadeGolem.MODID,
                "textures/entity/spiderqueen/" + name + ".png");
    }
}
