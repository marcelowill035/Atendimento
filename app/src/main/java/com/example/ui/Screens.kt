package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.QueueViewModel
import com.example.Ticket
import kotlinx.coroutines.delay
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

// Theme Colors Accent - "Geometric Balance" Light Theme
val PrimaryColor = Color(0xFF6750A4)      // Deep Purple
val SecondaryColor = Color(0xFFE8DEF8)    // Light Lavender-purple
val AccentColor = Color(0xFF6750A4)       // Primary Accent
val BackgroundDark = Color(0xFFFDF8F6)    // Warm Off-white Background
val SurfaceDark = Color(0xFFFFFFFF)       // Pure White Card Surface
val BorderColor = Color(0xFFCAC4D0)       // M3 light grey border

// Custom Bottom Navigation Bar styling
val NavigationBarBg = Color(0xFFF3EDF7)
val SelectedItemColor = Color(0xFF1D192B)
val SelectedIndicatorColor = Color(0xFFE8DEF8)
val UnselectedItemColor = Color(0xFF49454F)

// Text Colors for Light Theme
val TextColorPrimary = Color(0xFF1C1B1F)   // Dark Charcoal Text
val TextColorSecondary = Color(0xFF49454F) // Medium Slate Text

// -------------------------------------------------------------
// 1. SCREEN: REGISTER / GERADOR DE SENHA
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(viewModel: QueueViewModel) {
    var nome by remember { mutableStateOf("") }
    var customId by remember { mutableStateOf("") }
    var snackbarMessage by remember { mutableStateOf<String?>(null) }
    
    val tickets by viewModel.tickets.collectAsState()
    val isConnected by viewModel.isSupabaseConfigured.collectAsState()
    val connectionText by viewModel.connectionStatus.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    val myWaitingTickets = tickets.filter { it.status == "Aguardando" }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(PrimaryColor, PrimaryColor.copy(alpha = 0.8f))
                        )
                    )
                    .padding(24.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Column {
                    Text(
                        text = "GERADOR DE SENHAS",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Emita uma nova senha para entrar na fila de atendimento.",
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Form Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderColor),
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Top
                ) {
                    Text(
                        text = "Dados da Senha",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextColorPrimary
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Name Input
                    OutlinedTextField(
                        value = nome,
                        onValueChange = { nome = it },
                        label = { Text("Nome do Cliente", color = TextColorSecondary) },
                        placeholder = { Text("Ex: Maria Oliveira", color = TextColorSecondary.copy(alpha = 0.5f)) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = PrimaryColor
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("nome_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextColorPrimary,
                            unfocusedTextColor = TextColorPrimary,
                            focusedBorderColor = PrimaryColor,
                            unfocusedBorderColor = BorderColor,
                            cursorColor = PrimaryColor,
                            focusedLabelColor = PrimaryColor,
                            unfocusedLabelColor = TextColorSecondary
                        ),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Custom ID Input (Optional)
                    OutlinedTextField(
                        value = customId,
                        onValueChange = { customId = it },
                        label = { Text("Prefixo / ID Personalizado (Opcional)", color = TextColorSecondary) },
                        placeholder = { Text("Ex: PRI-105 ou deixe em branco para auto", color = TextColorSecondary.copy(alpha = 0.5f)) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Label,
                                contentDescription = null,
                                tint = PrimaryColor
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_id_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextColorPrimary,
                            unfocusedTextColor = TextColorPrimary,
                            focusedBorderColor = PrimaryColor,
                            unfocusedBorderColor = BorderColor,
                            cursorColor = PrimaryColor,
                            focusedLabelColor = PrimaryColor,
                            unfocusedLabelColor = TextColorSecondary
                        ),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Active Operator Selector
                    val operators by viewModel.operators.collectAsState()
                    val activeOperators = operators.filter { it.status == "Ativo" }
                    var selectedOperator by remember { mutableStateOf<com.example.Operador?>(null) }

                    Text(
                        text = "Selecionar Atendente Ativo:",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextColorSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    if (activeOperators.isEmpty()) {
                        Text(
                            text = "Nenhum atendente ativo disponível. Acesse 'Operadores' no menu para cadastrar e ativar.",
                            fontSize = 12.sp,
                            color = Color(0xFFC62828),
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            item {
                                FilterChip(
                                    selected = selectedOperator == null,
                                    onClick = { selectedOperator = null },
                                    label = { Text("Nenhum") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryColor,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                            items(activeOperators) { op ->
                                val imageBitmap = remember(op.foto) {
                                    if (op.foto.startsWith("data:image") || op.foto.length > 50) {
                                        decodeBase64ToImageBitmap(op.foto)
                                    } else {
                                        null
                                    }
                                }
                                FilterChip(
                                    selected = selectedOperator?.id == op.id,
                                    onClick = { selectedOperator = op },
                                    label = { Text(op.atendedor) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(PrimaryColor.copy(alpha = 0.1f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (imageBitmap != null) {
                                                Image(
                                                    bitmap = imageBitmap,
                                                    contentDescription = null,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            } else {
                                                val isEmoji = op.foto.length <= 2
                                                if (isEmoji) {
                                                    Text(text = op.foto, fontSize = 14.sp)
                                                } else {
                                                    Text(
                                                        text = op.atendedor.take(1).uppercase(),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = PrimaryColor
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = PrimaryColor,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Generate Button
                    Button(
                        onClick = {
                            if (nome.trim().isEmpty()) {
                                snackbarMessage = "Por favor, digite o nome do cliente."
                            } else {
                                val success = viewModel.registerNewTicket(nome, customId, selectedOperator?.atendedor)
                                if (success) {
                                    snackbarMessage = "Senha gerada com sucesso!"
                                    nome = ""
                                    customId = ""
                                    selectedOperator = null
                                } else {
                                    snackbarMessage = "Erro ao gerar a senha."
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("gerar_senha_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryColor)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Icon(Icons.Default.AddCard, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("GERAR SENHA", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    HorizontalDivider(color = BorderColor)
                    Spacer(modifier = Modifier.height(16.dp))

                    // Queue status overview
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Pessoas Aguardando:",
                                fontSize = 14.sp,
                                color = TextColorSecondary
                            )
                            Text(
                                text = "${myWaitingTickets.size} pessoas na fila",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentColor
                            )
                        }

                        // Connection chip indicator
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50.dp))
                                .background(if (isConnected) Color(0xFFE8F5E9) else Color(0xFFECEFF1))
                                .border(1.dp, if (isConnected) Color(0xFF81C784) else BorderColor, CircleShape)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isConnected) Color(0xFF2E7D32) else Color(0xFF78909C))
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isConnected) "Supabase Sinc" else "Modo Local",
                                    color = if (isConnected) Color(0xFF2E7D32) else Color(0xFF37474F),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Animated Snackbar notification
        if (snackbarMessage != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 30.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryColor,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = snackbarMessage!!,
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                        IconButton(
                            onClick = { snackbarMessage = null },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Fechar", tint = Color.White)
                        }
                    }
                }
                LaunchedEffect(snackbarMessage) {
                    delay(4000)
                    snackbarMessage = null
                }
            }
        }
    }
}


// -------------------------------------------------------------
// 2. SCREEN: ESTAÇÃO MOBILE DE ATENDIMENTO (Operator Panel)
// -------------------------------------------------------------
@Composable
fun MobileStationScreen(viewModel: QueueViewModel) {
    var selectedDesk by remember { mutableStateOf("Guichê 1") }
    val desks = listOf("Guichê 1", "Guichê 2", "Guichê 3", "Guichê 4", "Sala A", "Sala B", "Triagem")
    var isDropdownExpanded by remember { mutableStateOf(false) }

    val tickets by viewModel.tickets.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    val waitingTickets = tickets.filter { it.status == "Aguardando" }
    val activeTickets = tickets.filter { it.status == "Chamado" || it.status == "Atendido" }.reversed()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Hero Operator banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(130.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(PrimaryColor, PrimaryColor.copy(alpha = 0.85f))
                    )
                )
                .padding(20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ESTAÇÃO DE ATENDIMENTO",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Selecione o seu local de atendimento e chame as senhas.",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
                Icon(
                    Icons.Default.SupportAgent,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(48.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Desk selector Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderColor),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Identificação do Operador",
                    color = TextColorPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                
                // Select desk dropdown trigger
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(BackgroundDark)
                        .border(1.dp, BorderColor, RoundedCornerShape(12.dp))
                        .clickable { isDropdownExpanded = !isDropdownExpanded }
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Storefront, contentDescription = null, tint = PrimaryColor)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(text = selectedDesk, color = TextColorPrimary, fontWeight = FontWeight.Bold)
                        }
                        Icon(
                            if (isDropdownExpanded) Icons.Default.ArrowDropUp else Icons.Default.ArrowDropDown,
                            contentDescription = null,
                            tint = TextColorPrimary
                        )
                    }

                    DropdownMenu(
                        expanded = isDropdownExpanded,
                        onDismissRequest = { isDropdownExpanded = false },
                        modifier = Modifier
                            .background(SurfaceDark)
                            .border(1.dp, BorderColor)
                    ) {
                        desks.forEach { desk ->
                            DropdownMenuItem(
                                text = { Text(desk, color = TextColorPrimary) },
                                onClick = {
                                    selectedDesk = desk
                                    isDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Large "CHAMAR PRÓXIMO" Action Button - Geometric Balance Rounded-Full Shape
        Button(
            onClick = { viewModel.callNextTicket(selectedDesk) },
            enabled = waitingTickets.isNotEmpty() && !isLoading,
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .testTag("chamar_proximo_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = PrimaryColor,
                disabledContainerColor = PrimaryColor.copy(alpha = 0.15f)
            ),
            shape = RoundedCornerShape(50.dp) // rounded-full as specified in design HTML
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Campaign,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = if (waitingTickets.isNotEmpty()) Color.White else Color.Gray
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "CHAMAR PRÓXIMA SENHA",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (waitingTickets.isNotEmpty()) Color.White else Color.Gray
                    )
                    Text(
                        text = "${waitingTickets.size} aguardando na fila",
                        fontSize = 11.sp,
                        color = if (waitingTickets.isNotEmpty()) Color.White.copy(alpha = 0.8f) else Color.Gray
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // History lists tabs
        Text(
            text = "Status da Fila e Chamadas Recentes",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = TextColorPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            textAlign = TextAlign.Start
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Section Waiting Tickets
            if (waitingTickets.isNotEmpty()) {
                item {
                    Text(
                        text = "Aguardando Atendimento (${waitingTickets.size})",
                        color = PrimaryColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(waitingTickets) { ticket ->
                    WaitingTicketItem(ticket = ticket) {
                        // Call manually
                        viewModel.updateTicketStatus(ticket.id_senha, "Chamado", selectedDesk)
                    }
                }
            }

            // Section Active / Recent Tickets
            if (activeTickets.isNotEmpty()) {
                item {
                    Text(
                        text = "Chamados / Atendidos Recentemente (${activeTickets.size})",
                        color = TextColorSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
                items(activeTickets) { ticket ->
                    ActiveTicketItem(
                        ticket = ticket,
                        onRecall = { viewModel.recallTicket(ticket, selectedDesk) },
                        onFinish = { viewModel.updateTicketStatus(ticket.id_senha, "Atendido", ticket.destino ?: selectedDesk) },
                        onCancel = { viewModel.updateTicketStatus(ticket.id_senha, "Cancelado", ticket.destino) }
                    )
                }
            }

            if (waitingTickets.isEmpty() && activeTickets.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(40.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhuma senha registrada ainda hoje.",
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WaitingTicketItem(ticket: Ticket, onCall: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderColor),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(PrimaryColor.copy(alpha = 0.15f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = ticket.id_senha,
                            fontWeight = FontWeight.Black,
                            color = PrimaryColor,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = ticket.nome,
                        color = TextColorPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.AccessTime,
                        contentDescription = null,
                        tint = TextColorSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Entrada: ${ticket.horario_entrada}",
                        color = TextColorSecondary,
                        fontSize = 12.sp
                    )
                }
                ticket.operador?.let { opName ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Person,
                            contentDescription = null,
                            tint = PrimaryColor.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Atendente: $opName",
                            color = TextColorSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            Button(
                onClick = onCall,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryColor),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Chamar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun ActiveTicketItem(
    ticket: Ticket,
    onRecall: () -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit
) {
    val isCalling = ticket.status == "Chamado"
    val isFinished = ticket.status == "Atendido"
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isCalling) SurfaceDark else SurfaceDark.copy(alpha = 0.5f)
        ),
        border = BorderStroke(
            1.dp,
            if (isCalling) PrimaryColor.copy(alpha = 0.5f) else BorderColor
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = ticket.id_senha,
                            fontWeight = FontWeight.Bold,
                            color = if (isCalling) PrimaryColor else TextColorSecondary,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = ticket.nome,
                            color = if (isCalling) TextColorPrimary else TextColorSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Encaminhado para: ${ticket.destino ?: "---"}",
                        color = if (isCalling) TextColorSecondary else TextColorSecondary.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                    ticket.operador?.let { opName ->
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Atendente: $opName",
                            color = TextColorSecondary.copy(alpha = 0.8f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }

                // Status tag indicator
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when {
                                isCalling -> PrimaryColor.copy(alpha = 0.12f)
                                isFinished -> Color(0xFFE8F5E9)
                                else -> Color(0xFFFFEBEE)
                            }
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = ticket.status,
                        color = when {
                            isCalling -> PrimaryColor
                            isFinished -> Color(0xFF2E7D32)
                            else -> Color(0xFFC62828)
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Quick actions if it is currently calling
            if (isCalling) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = BorderColor.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(8.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Cancel
                    TextButton(
                        onClick = onCancel,
                        colors = ButtonDefaults.textButtonColors(contentColor = TextColorSecondary)
                    ) {
                        Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Dispensar", fontSize = 11.sp)
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Recall out loud
                    OutlinedButton(
                        onClick = onRecall,
                        border = BorderStroke(1.dp, PrimaryColor),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryColor),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Re-Chamar", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Finish
                    Button(
                        onClick = onFinish,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Atender", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }
    }
}


// -------------------------------------------------------------
// 3. SCREEN: TV / LOBBY DISPLAY PANEL (Painel Local)
// -------------------------------------------------------------
@Composable
fun TvPanelScreen(viewModel: QueueViewModel) {
    val tickets by viewModel.tickets.collectAsState()
    
    // Find the latest called ticket (status == "Chamado")
    val calledTickets = tickets.filter { it.status == "Chamado" }.sortedByDescending { it.id_senha }
    val latestCalled = calledTickets.firstOrNull()

    // Get previous called tickets for historical queue
    val historicalItems = tickets.filter { it.status == "Atendido" || it.status == "Chamado" }
        .takeLast(4)
        .reversed()

    // Screen Flash call animation states
    val transition = rememberInfiniteTransition(label = "TvFlash")
    val flashColor by transition.animateColor(
        initialValue = SurfaceDark,
        targetValue = if (latestCalled != null) PrimaryColor.copy(alpha = 0.2f) else SurfaceDark,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "TvFlash"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BackgroundDark)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Upper Title Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.LiveTv,
                    contentDescription = null,
                    tint = PrimaryColor,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "PAINEL DE ATENDIMENTO",
                    color = TextColorPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(PrimaryColor.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "LOBBY TV",
                    color = PrimaryColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Active Large Call Section
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1.3f)
                .shadow(16.dp, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = flashColor),
            border = BorderStroke(2.dp, if (latestCalled != null) PrimaryColor else BorderColor)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "SENHA CHAMADA",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColorSecondary,
                    letterSpacing = 3.sp
                )
                
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = latestCalled?.id_senha ?: "---",
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Black,
                    color = PrimaryColor,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 100.sp
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = latestCalled?.nome ?: "Aguardando próxima chamada",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColorPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                latestCalled?.operador?.let { opName ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Atendente: $opName",
                        fontSize = 16.sp,
                        color = TextColorSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50.dp))
                        .background(PrimaryColor)
                        .padding(horizontal = 36.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = latestCalled?.destino?.uppercase() ?: "---",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        letterSpacing = 2.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // History Previous Tickets List Section
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderColor)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "CHAMADAS ANTERIORES",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextColorSecondary,
                    letterSpacing = 1.sp
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (historicalItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhuma senha anterior listada.",
                            color = Color.Gray,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        historicalItems.forEach { ticket ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BackgroundDark)
                                    .border(1.dp, BorderColor, RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = ticket.id_senha,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryColor,
                                        fontSize = 18.sp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = ticket.nome,
                                            color = TextColorPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 140.dp)
                                        )
                                        ticket.operador?.let { opName ->
                                            Text(
                                                text = "Atendente: $opName",
                                                color = TextColorSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 120.dp)
                                            )
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(PrimaryColor.copy(alpha = 0.12f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = ticket.destino ?: "Atend.",
                                        color = PrimaryColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


// -------------------------------------------------------------
// 4. SCREEN: CONFIGURAÇÃO DO SUPABASE / DEV OPTIONS
// -------------------------------------------------------------
@Composable
fun SettingsScreen(viewModel: QueueViewModel) {
    val context = LocalContext.current
    val initialUrl by viewModel.supabaseUrl.collectAsState()
    val initialKey by viewModel.supabaseKey.collectAsState()
    val isConnected by viewModel.isSupabaseConfigured.collectAsState()
    val connectionText by viewModel.connectionStatus.collectAsState()
    val lastError by viewModel.lastError.collectAsState()

    val webServerIp by viewModel.webServerIp.collectAsState()
    val isWebServerRunning by viewModel.isWebServerRunning.collectAsState()

    var urlInput by remember(initialUrl) { mutableStateOf(initialUrl) }
    var keyInput by remember(initialKey) { mutableStateOf(initialKey) }
    var snackbarMsg by remember { mutableStateOf<String?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Screen Header Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(SurfaceDark)
                        .border(1.dp, BorderColor, RoundedCornerShape(20.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = PrimaryColor, modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("CONFIGURAÇÕES E REDE", fontWeight = FontWeight.Bold, color = TextColorPrimary, fontSize = 16.sp)
                            Text("Sincronize com o Supabase e configure o Painel Web.", color = TextColorSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Connection Status Box
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isConnected) Color(0xFFE8F5E9) else SurfaceDark
                    ),
                    border = BorderStroke(1.dp, if (isConnected) Color(0xFF81C784) else BorderColor),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Status da Integração", fontSize = 12.sp, color = TextColorSecondary)
                            Text(
                                text = connectionText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isConnected) Color(0xFF2E7D32) else PrimaryColor
                            )
                        }
                        Icon(
                            if (isConnected) Icons.Default.CloudQueue else Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = if (isConnected) Color(0xFF2E7D32) else PrimaryColor,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            if (lastError != null) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Erro do Supabase Detectado", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = lastError ?: "",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Atenção: Se o erro indicar que a tabela ou coluna não existe (ex: 'relation \"operadores\" does not exist' ou 'column \"operador\" does not exist'), você precisa rodar o script SQL atualizado abaixo no SQL Editor do seu Supabase para criar as tabelas e desabilitar o RLS (Row Level Security).",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = { viewModel.clearLastError() },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("Limpar Erro")
                            }
                        }
                    }
                }
            }

            // Real-Time Local Web Server Panel Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, BorderColor),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Servidor Painel Web Local", fontWeight = FontWeight.Bold, color = TextColorPrimary)
                                Text("Acesse de qualquer dispositivo na mesma rede WiFi", fontSize = 11.sp, color = TextColorSecondary)
                            }
                            Switch(
                                checked = isWebServerRunning,
                                onCheckedChange = { isChecked ->
                                    if (isChecked) viewModel.startWebServer() else viewModel.stopWebServer()
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (isWebServerRunning && webServerIp != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(BackgroundDark)
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Text("🔗 Endereço do Painel:", fontSize = 11.sp, color = TextColorSecondary)
                                    Text(
                                        text = "http://$webServerIp:8080",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black,
                                        color = PrimaryColor
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Digite esta URL no navegador da sua TV, Tablet ou PC para ver as chamadas em tempo real com som!",
                                        fontSize = 11.sp,
                                        color = TextColorSecondary
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Servidor Web inativo. Ligue a chave para habilitar o endereço.",
                                fontSize = 12.sp,
                                color = TextColorSecondary
                            )
                        }
                    }
                }
            }

            // Supabase API credentials config
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, BorderColor),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Configuração Supabase", fontWeight = FontWeight.Bold, color = TextColorPrimary)
                        Text("Insira as credenciais do seu projeto para sincronizar os dados.", fontSize = 11.sp, color = TextColorSecondary)
                        
                        Spacer(modifier = Modifier.height(16.dp))

                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("URL do Projeto", color = TextColorSecondary) },
                            placeholder = { Text("https://xxxx.supabase.co") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextColorPrimary,
                                unfocusedTextColor = TextColorPrimary,
                                focusedBorderColor = PrimaryColor,
                                unfocusedBorderColor = BorderColor,
                                focusedLabelColor = PrimaryColor,
                                unfocusedLabelColor = TextColorSecondary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            label = { Text("Anon API Key", color = TextColorSecondary) },
                            placeholder = { Text("eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...") },
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = TextColorPrimary,
                                unfocusedTextColor = TextColorPrimary,
                                focusedBorderColor = PrimaryColor,
                                unfocusedBorderColor = BorderColor,
                                focusedLabelColor = PrimaryColor,
                                unfocusedLabelColor = TextColorSecondary
                            ),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.clearSupabaseConfig()
                                    urlInput = ""
                                    keyInput = ""
                                    snackbarMsg = "Configurações limpas! Voltou ao modo local offline."
                                },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, PrimaryColor),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryColor)
                            ) {
                                Text("Limpar")
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Button(
                                onClick = {
                                    if (urlInput.trim().isEmpty() || keyInput.trim().isEmpty()) {
                                        snackbarMsg = "Por favor, preencha a URL e a Anon Key."
                                    } else {
                                        viewModel.saveSupabaseConfig(urlInput, keyInput)
                                        snackbarMsg = "Configurações salvas!"
                                    }
                                },
                                modifier = Modifier.weight(1.5f),
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryColor)
                            ) {
                                Text("Salvar e Conectar")
                            }
                        }
                    }
                }
            }

            // Database setup SQL guide
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, BorderColor),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Code, contentDescription = null, tint = PrimaryColor)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Estrutura SQL do Banco", fontWeight = FontWeight.Bold, color = TextColorPrimary)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Copie e cole este script SQL no SQL Editor do seu Supabase para criar a tabela correta:",
                            fontSize = 11.sp,
                            color = TextColorSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(BackgroundDark)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = """
-- 1. Criar tabela de Senhas (tickets)
CREATE TABLE IF NOT EXISTS tickets (
  id_senha TEXT PRIMARY KEY,
  nome TEXT NOT NULL,
  horario_entrada TEXT NOT NULL,
  status TEXT NOT NULL,
  destino TEXT,
  operador TEXT,
  created_at TIMESTAMP WITH TIME ZONE DEFAULT timezone('utc'::text, now()) NOT NULL
);

-- 2. Criar tabela de Operadores
CREATE TABLE IF NOT EXISTS operadores (
  id TEXT PRIMARY KEY,
  atendedor TEXT NOT NULL,
  foto TEXT NOT NULL,
  status TEXT NOT NULL,
  created_at TIMESTAMP WITH TIME ZONE DEFAULT timezone('utc'::text, now()) NOT NULL
);

-- 3. IMPORTANTE: Desabilitar RLS (Row Level Security) nas duas tabelas
-- Sem isso, o Supabase rejeita qualquer salvamento feito pelo aplicativo!
ALTER TABLE tickets DISABLE ROW LEVEL SECURITY;
ALTER TABLE operadores DISABLE ROW LEVEL SECURITY;

-- 4. CASO JÁ TENHA AS TABELAS: Se você já tinha as tabelas criadas antes,
-- execute este comando para adicionar a coluna 'operador' que é necessária:
ALTER TABLE tickets ADD COLUMN IF NOT EXISTS operador TEXT;
                                """.trimIndent(),
                                fontSize = 10.sp,
                                color = PrimaryColor,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                            )
                        }
                    }
                }
            }

            // Queue reset panel
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark.copy(alpha = 0.3f)),
                    border = BorderStroke(1.dp, Color(0xFFC62828).copy(alpha = 0.2f)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Controle da Fila", fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                        Text("Zera a fila atual e limpa todas as senhas registradas (Local/Supabase).", fontSize = 11.sp, color = TextColorSecondary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                viewModel.clearAllQueue()
                                snackbarMsg = "A fila de senhas foi completamente limpa."
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("LIMPAR TODAS AS SENHAS", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Animated toast snackbar
        if (snackbarMsg != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 30.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryColor,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(snackbarMsg!!, color = Color.White)
                        Spacer(modifier = Modifier.width(10.dp))
                        IconButton(onClick = { snackbarMsg = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = null, tint = Color.White)
                        }
                    }
                }
                LaunchedEffect(snackbarMsg) {
                    delay(4000)
                    snackbarMsg = null
                }
            }
        }
    }
}

fun decodeBase64ToImageBitmap(base64Str: String): ImageBitmap? {
    return try {
        val pureBase64 = if (base64Str.contains(",")) {
            base64Str.substringAfter(",")
        } else {
            base64Str
        }
        val decodedBytes = Base64.decode(pureBase64, Base64.DEFAULT)
        val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
        bitmap?.asImageBitmap()
    } catch (e: Exception) {
        null
    }
}

// -------------------------------------------------------------
// 5. SCREEN: OPERATORS CRUD MANAGEMENT
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OperatorsScreen(viewModel: QueueViewModel) {
    val operators by viewModel.operators.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    
    var showAddDialog by remember { mutableStateOf(false) }
    var operatorToEdit by remember { mutableStateOf<com.example.Operador?>(null) }
    
    // Form fields
    var nameInput by remember { mutableStateOf("") }
    var photoInput by remember { mutableStateOf("👨‍💼") }
    var statusInput by remember { mutableStateOf("Ativo") } // "Ativo" or "Inativo"
    
    val avatarPresets = listOf("👨‍💼", "👩‍💼", "👨‍💻", "👩‍💻", "👤", "💼", "⭐", "⚡")

    val context = LocalContext.current
    val pickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            try {
                val inputStream = context.contentResolver.openInputStream(it)
                val bytes = inputStream?.readBytes()
                inputStream?.close()
                if (bytes != null) {
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bitmap != null) {
                        val maxDimension = 300
                        val scaledBitmap = if (bitmap.width > maxDimension || bitmap.height > maxDimension) {
                            val aspectRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
                            val (newWidth, newHeight) = if (bitmap.width > bitmap.height) {
                                maxDimension to (maxDimension / aspectRatio).toInt()
                            } else {
                                (maxDimension * aspectRatio).toInt() to maxDimension
                            }
                            android.graphics.Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
                        } else {
                            bitmap
                        }
                        val outputStream = java.io.ByteArrayOutputStream()
                        scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, outputStream)
                        val compressedBytes = outputStream.toByteArray()
                        val base64 = Base64.encodeToString(compressedBytes, Base64.NO_WRAP)
                        photoInput = "data:image/jpeg;base64,$base64"
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        text = "GERENCIAR OPERADORES", 
                        fontWeight = FontWeight.Bold,
                        color = TextColorPrimary,
                        fontSize = 18.sp
                    ) 
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BackgroundDark),
                actions = {
                    IconButton(onClick = { viewModel.forceSync() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sincronizar", tint = PrimaryColor)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    nameInput = ""
                    photoInput = "👨‍💼"
                    statusInput = "Ativo"
                    showAddDialog = true
                },
                containerColor = PrimaryColor,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("add_operator_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Adicionar Operador")
            }
        },
        containerColor = BackgroundDark
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp)
        ) {
            if (operators.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        Icons.Default.People,
                        contentDescription = null,
                        tint = BorderColor,
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Nenhum operador cadastrado",
                        color = TextColorSecondary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Toque no botão + para adicionar seu primeiro atendente.",
                        color = TextColorSecondary.copy(alpha = 0.7f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(operators) { op ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("operator_card_${op.id}"),
                            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                            border = BorderStroke(1.dp, BorderColor),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Avatar circle
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(PrimaryColor.copy(alpha = 0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val imageBitmap = remember(op.foto) {
                                        if (op.foto.startsWith("data:image") || op.foto.length > 50) {
                                            decodeBase64ToImageBitmap(op.foto)
                                        } else {
                                            null
                                        }
                                    }
                                    if (imageBitmap != null) {
                                        Image(
                                            bitmap = imageBitmap,
                                            contentDescription = "Foto de ${op.atendedor}",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        val isEmoji = avatarPresets.contains(op.foto) || op.foto.length <= 2
                                        if (isEmoji) {
                                            Text(text = op.foto, fontSize = 28.sp)
                                        } else {
                                            Text(
                                                text = op.atendedor.take(2).uppercase(),
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryColor
                                            )
                                        }
                                    }
                                }
                                
                                Spacer(modifier = Modifier.width(16.dp))
                                
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = op.atendedor,
                                        fontWeight = FontWeight.Bold,
                                        color = TextColorPrimary,
                                        fontSize = 16.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(if (op.status == "Ativo") Color(0xFF2E7D32) else Color(0xFFC62828))
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = op.status,
                                            fontSize = 12.sp,
                                            color = if (op.status == "Ativo") Color(0xFF2E7D32) else Color(0xFFC62828),
                                            fontWeight = FontWeight.Medium
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = "ID: ${op.id}",
                                            fontSize = 11.sp,
                                            color = TextColorSecondary.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                                
                                // Action buttons
                                Row {
                                    IconButton(
                                        onClick = {
                                            operatorToEdit = op
                                            nameInput = op.atendedor
                                            photoInput = op.foto
                                            statusInput = op.status
                                        }
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Editar", tint = PrimaryColor)
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteOperator(op.id) }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Deletar", tint = Color(0xFFC62828))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ADD OPERATOR DIALOG
    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Novo Operador", fontWeight = FontWeight.Bold, color = TextColorPrimary) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Nome do Atendedor") },
                        placeholder = { Text("Ex: Maria da Silva") },
                        modifier = Modifier.fillMaxWidth().testTag("add_op_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryColor,
                            focusedLabelColor = PrimaryColor,
                            unfocusedBorderColor = BorderColor,
                            focusedTextColor = TextColorPrimary,
                            unfocusedTextColor = TextColorPrimary
                        ),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text("Foto do Operador:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextColorSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(PrimaryColor.copy(alpha = 0.1f))
                                .border(1.dp, BorderColor, CircleShape)
                                .clickable { pickerLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            val imageBitmap = remember(photoInput) {
                                if (photoInput.startsWith("data:image") || photoInput.length > 50) {
                                    decodeBase64ToImageBitmap(photoInput)
                                } else {
                                    null
                                }
                            }
                            if (imageBitmap != null) {
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = "Foto selecionada",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                val isEmoji = avatarPresets.contains(photoInput) || photoInput.length <= 2
                                if (isEmoji) {
                                    Text(text = photoInput, fontSize = 32.sp)
                                } else {
                                    Text(
                                        text = if (nameInput.isNotBlank()) nameInput.take(2).uppercase() else "OP",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryColor
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        Button(
                            onClick = { pickerLauncher.launch("image/*") },
                            colors = ButtonDefaults.buttonColors(containerColor = SecondaryColor, contentColor = PrimaryColor),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fazer Upload de Foto", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text("Ou selecione um Avatar padrão:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextColorSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Horizontal flow of avatars
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        avatarPresets.forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (photoInput == preset) PrimaryColor.copy(alpha = 0.2f) else Color.Transparent)
                                    .border(1.5.dp, if (photoInput == preset) PrimaryColor else Color.Transparent, CircleShape)
                                    .clickable { photoInput = preset },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(preset, fontSize = 18.sp)
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Status Inicial:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextColorSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { statusInput = "Ativo" }) {
                            RadioButton(selected = statusInput == "Ativo", onClick = { statusInput = "Ativo" })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ativo", color = TextColorPrimary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { statusInput = "Inativo" }) {
                            RadioButton(selected = statusInput == "Inativo", onClick = { statusInput = "Inativo" })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Inativo", color = TextColorPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.isNotBlank()) {
                            viewModel.registerNewOperator(nameInput.trim(), photoInput, statusInput)
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryColor)
                ) {
                    Text("Salvar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Cancelar", color = TextColorSecondary)
                }
            },
            containerColor = SurfaceDark
        )
    }

    // EDIT OPERATOR DIALOG
    operatorToEdit?.let { op ->
        AlertDialog(
            onDismissRequest = { operatorToEdit = null },
            title = { Text("Editar Operador", fontWeight = FontWeight.Bold, color = TextColorPrimary) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Nome do Atendedor") },
                        modifier = Modifier.fillMaxWidth().testTag("edit_op_name_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = PrimaryColor,
                            focusedLabelColor = PrimaryColor,
                            unfocusedBorderColor = BorderColor,
                            focusedTextColor = TextColorPrimary,
                            unfocusedTextColor = TextColorPrimary
                        ),
                        singleLine = true
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text("Foto do Operador:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextColorSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(PrimaryColor.copy(alpha = 0.1f))
                                .border(1.dp, BorderColor, CircleShape)
                                .clickable { pickerLauncher.launch("image/*") },
                            contentAlignment = Alignment.Center
                        ) {
                            val imageBitmap = remember(photoInput) {
                                if (photoInput.startsWith("data:image") || photoInput.length > 50) {
                                    decodeBase64ToImageBitmap(photoInput)
                                } else {
                                    null
                                }
                            }
                            if (imageBitmap != null) {
                                Image(
                                    bitmap = imageBitmap,
                                    contentDescription = "Foto selecionada",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else {
                                val isEmoji = avatarPresets.contains(photoInput) || photoInput.length <= 2
                                if (isEmoji) {
                                    Text(text = photoInput, fontSize = 32.sp)
                                } else {
                                    Text(
                                        text = if (nameInput.isNotBlank()) nameInput.take(2).uppercase() else "OP",
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryColor
                                    )
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.width(16.dp))
                        
                        Button(
                            onClick = { pickerLauncher.launch("image/*") },
                            colors = ButtonDefaults.buttonColors(containerColor = SecondaryColor, contentColor = PrimaryColor),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fazer Upload de Foto", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Text("Ou selecione um Avatar padrão:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextColorSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    // Horizontal flow of avatars
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        avatarPresets.forEach { preset ->
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(if (photoInput == preset) PrimaryColor.copy(alpha = 0.2f) else Color.Transparent)
                                    .border(1.5.dp, if (photoInput == preset) PrimaryColor else Color.Transparent, CircleShape)
                                    .clickable { photoInput = preset },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(preset, fontSize = 18.sp)
                            }
                        }
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Status:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = TextColorSecondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { statusInput = "Ativo" }) {
                            RadioButton(selected = statusInput == "Ativo", onClick = { statusInput = "Ativo" })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ativo", color = TextColorPrimary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { statusInput = "Inativo" }) {
                            RadioButton(selected = statusInput == "Inativo", onClick = { statusInput = "Inativo" })
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Inativo", color = TextColorPrimary)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (nameInput.isNotBlank()) {
                            viewModel.updateOperator(op.id, nameInput.trim(), photoInput, statusInput)
                            operatorToEdit = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryColor)
                ) {
                    Text("Salvar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { operatorToEdit = null }) {
                    Text("Cancelar", color = TextColorSecondary)
                }
            },
            containerColor = SurfaceDark
        )
    }
}
