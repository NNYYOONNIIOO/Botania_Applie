# Botania Applie

## Introduction

Botania Applie is a Minecraft 1.12.2 mod that deeply integrates Botania's mana system with Applied Energistics 2 (AE2). It allows players to store mana in AE2 storage cells and manage mana transmission through ME networks.

***

## Main Features

### Mana Storage Cells

*   Multiple capacity mana storage cells: 1k, 4k, 16k, 64k, 256k, 1M, 4M, 16M, 64M, 256M, 1G
*   Compatible with AE2 drives
*   View stored mana in ME terminals

***

### Fluix Mana Pool

*   Combines Botania mana pool with AE2 network functionality
*   Occupies 1 ME channel
*   Access mana from the network when connected
*   Supports mana infusion recipes
*   Automatically disconnects when offline

***

### ME Terminal Integration

*   Display virtual mana fluid in ME terminals
*   Quick interaction with mana containers:
    *   Left-click: Execute mana exchange (fill/extract)
    *   Right-click: Deposit item into network
*   Supports special mana containers like Terra Shatterer

### CrazyAE Integration

*   When CrazyAE is installed, its Botania mechanical machines and Mana Import/Export Buses can access mana stored in Botania Applie's mana cells on the same ME network.
*   The integration is limited to CrazyAE machine access points; it does not replace or patch AE2's global grid storage cache.

***

## Dependencies

| Mod                               |Version       |
| --------------------------------- |------------- |
| Minecraft                         |1.12.2        |
| Forge                             |14.23.5.2859+ |
| Botania                           |r1.10-364     |
| Applied Energistics 2 (UEL)       |v0.56.7+      |
| AE2 Fluid Craft-Rework Unofficial |2.7.10+       |
