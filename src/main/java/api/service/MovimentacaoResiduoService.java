package api.service;

import api.dto.MovimentacaoResiduoRequestDTO;
import api.dto.MovimentacaoResiduoResponseDTO;
import api.enums.TipoMovimentacaoResiduo;
import api.mapper.MovimentacaoResiduoMapper;
import api.messaging.MovimentacaoResiduoEventoPublisher;
import api.repository.MaterialRepository;
import api.repository.MovimentacaoResiduoRepository;
import org.springframework.stereotype.Service;

import java.util.List;

// CAMADA: Service
// RESPONSABILIDADE: cadastrar e consultar movimentações de resíduos.
// REGRAS:
//         R1: A quantidade de uma movimentação de saida não pode ser maior que o a soma das quantidades totais das movimentações
//             daquele material
//         R2: Movimentações com o tipo 'SAIDA' devem possuir quantidade negativa, e movimentações do tipo 'ENTRADA' devem possuir
//             quantidade positiva
// EVENTOS: ao registrar uma movimentação, publica "movimentacao.registrada" no RabbitMQ e responde
//          sem esperar; o AlertaResiduoListener processa o evento depois (carta bônus C★).
//
// ROTAS ATENDIDAS: GET /movimentacoesResiduos (com o filtro opcional ?materialId=), GET /movimentacoesResiduos/{id}, POST /movimentacoesResiduos e DELETE /movimentacoesResiduos/{id} (/movimentacoesResiduos em docs/contrato-da-api.md)
// SITUAÇÃO: implementada
@Service
public class MovimentacaoResiduoService {

    private final MovimentacaoResiduoRepository movimentacaoResiduoRepository;
    private final MovimentacaoResiduoMapper movimentacaoResiduoMapper;
    private final MaterialRepository materialRepository;
    private final MovimentacaoResiduoEventoPublisher eventos;

    public MovimentacaoResiduoService(MovimentacaoResiduoRepository movimentacaoResiduoRepository, MovimentacaoResiduoMapper movimentacaoResiduoMapper, MaterialRepository materialRepository, MovimentacaoResiduoEventoPublisher eventos) {
        this.movimentacaoResiduoRepository = movimentacaoResiduoRepository;
        this.movimentacaoResiduoMapper = movimentacaoResiduoMapper;
        this.materialRepository = materialRepository;
        this.eventos = eventos;
    }

    // materialId é opcional. Sem ele, a resposta é a lista de todas as movimentações;
    // com ele, vira o extrato de um material. As duas consultas já saem ordenadas da
    // movimentação mais recente para a mais antiga.
    //
    // Um materialId que não existe devolve lista vazia, e não 404: filtro que não encontra
    // nada é um resultado vazio, não um recurso inexistente.
    public List<MovimentacaoResiduoResponseDTO> listar(Long materialId) {
        var movimentacoes = materialId == null
                ? this.movimentacaoResiduoRepository.findAllByOrderByCriadoEmDesc()
                : this.movimentacaoResiduoRepository.findByMaterialIdOrderByCriadoEmDesc(materialId);

        return movimentacaoResiduoMapper.toResponseList(movimentacoes);
    }

    public MovimentacaoResiduoResponseDTO listarPorId(Long id) {
        var movimentacaoResiduo = this.movimentacaoResiduoRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Movimentação de resíduo não encontrada!"));

        return this.movimentacaoResiduoMapper.toResponse(movimentacaoResiduo);
    }

    public MovimentacaoResiduoResponseDTO criar(MovimentacaoResiduoRequestDTO requestDTO) {
        var material = this.materialRepository.findById(requestDTO.materialId()).orElseThrow(() -> new RecursoNaoEncontradoException("Material não encontrado!"));

        var tipo = requestDTO.movimentacaoResiduo();
        var qtd = requestDTO.quantidade();
        if ((tipo == TipoMovimentacaoResiduo.SAIDA && qtd >= 0) || (tipo == TipoMovimentacaoResiduo.ENTRADA && qtd <= 0)) {
            throw new RegraDeNegocioException("Saída deve ter quantidade negativa e entrada, positiva!");
        }

        if (requestDTO.movimentacaoResiduo() == TipoMovimentacaoResiduo.SAIDA) {
            double saldo = this.movimentacaoResiduoRepository.somarQuantidadePorMaterial(material.getId());
            double saldoAposSaida = saldo + requestDTO.quantidade();

            if (saldoAposSaida < 0) {
                throw new RegraDeNegocioException("Saída de " + Math.abs(requestDTO.quantidade())
                        + " excede o saldo disponível de " + saldo + " do material!");
            }
        }

        var movimentacaoResiduo = this.movimentacaoResiduoRepository.save(movimentacaoResiduoMapper.toEntity(requestDTO, material));

        // Grava primeiro, publica depois. O trabalho pesado (alertas) fica com o consumidor;
        // a requisição responde 201 sem esperar por ele, e o broker fora do ar não a derruba.
        this.eventos.publicarRegistrada(movimentacaoResiduo);

        return this.movimentacaoResiduoMapper.toResponse(movimentacaoResiduo);
    }

    public void remover(Long id) {
        var movimentacaoResiduo = this.movimentacaoResiduoRepository.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Movimentação de resíduo não encontrada!"));

        this.movimentacaoResiduoRepository.delete(movimentacaoResiduo);
    }
}
